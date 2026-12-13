package com.example.pantherlauncher

import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.text.Editable
import android.text.TextWatcher
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class AppEntry(
    val label: String,
    val packageName: String,
    val activityName: String,
    val icon: Drawable
)

class MainActivity : AppCompatActivity() {

    private lateinit var dayOfWeekText: TextView
    private lateinit var dateText: TextView
    private lateinit var searchInput: EditText
    private lateinit var appsRecycler: RecyclerView
    private lateinit var adapter: AppListAdapter

    private var allApps: List<AppEntry> = emptyList()

    private val pinnedPackages = setOf(
        "com.android.chrome",
        "com.google.android.youtube",
        "com.google.android.googlequicksearchbox",
        "com.samsung.android.messaging",
        "com.google.android.apps.messaging",
        "com.samsung.android.dialer",
        "com.sec.android.app.camera",
        "org.telegram.messenger"
    )

    private val timeAndPackageReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_TIME_TICK,
                Intent.ACTION_TIME_CHANGED,
                Intent.ACTION_TIMEZONE_CHANGED,
                Intent.ACTION_DATE_CHANGED -> updateDateHeader()
                Intent.ACTION_PACKAGE_ADDED,
                Intent.ACTION_PACKAGE_REMOVED,
                Intent.ACTION_PACKAGE_CHANGED -> loadInstalledApps()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        configureEdgeToEdge()
        setContentView(R.layout.activity_main)

        dayOfWeekText = findViewById(R.id.dayOfWeekText)
        dateText = findViewById(R.id.dateText)
        searchInput = findViewById(R.id.searchInput)
        appsRecycler = findViewById(R.id.appsRecycler)
        val contentContainer: View = findViewById(R.id.contentContainer)
        val crossMark: View = findViewById(R.id.crossMark)

        ViewCompat.setOnApplyWindowInsetsListener(contentContainer) { view, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            view.setPadding(
                bars.left + dp(20),
                bars.top + dp(18),
                bars.right + dp(20),
                bars.bottom + dp(16)
            )
            insets
        }

        adapter = AppListAdapter(
            onClick = { launchApp(it) },
            onLongClick = { openAppInfo(it) }
        )
        appsRecycler.layoutManager = LinearLayoutManager(this)
        appsRecycler.adapter = adapter

        crossMark.setOnClickListener { toggleSearch() }

        searchInput.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                applyFilter(s?.toString().orEmpty())
            }
            override fun afterTextChanged(s: Editable?) = Unit
        })

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (searchInput.visibility == View.VISIBLE) {
                    searchInput.text.clear()
                    searchInput.visibility = View.GONE
                    hideKeyboard()
                    applyFilter("")
                }
            }
        })

        updateDateHeader()
        loadInstalledApps()
    }

    override fun onStart() {
        super.onStart()
        val timeFilter = IntentFilter().apply {
            addAction(Intent.ACTION_TIME_TICK)
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
            addAction(Intent.ACTION_DATE_CHANGED)
        }
        registerReceiver(timeAndPackageReceiver, timeFilter)

        val pkgFilter = IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addAction(Intent.ACTION_PACKAGE_CHANGED)
            addDataScheme("package")
        }
        registerReceiver(timeAndPackageReceiver, pkgFilter)
        updateDateHeader()
    }

    override fun onStop() {
        super.onStop()
        runCatching { unregisterReceiver(timeAndPackageReceiver) }
    }

    private fun configureEdgeToEdge() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.statusBarColor = Color.TRANSPARENT
        window.navigationBarColor = Color.TRANSPARENT
        WindowInsetsControllerCompat(window, window.decorView).apply {
            isAppearanceLightStatusBars = false
            isAppearanceLightNavigationBars = false
        }
    }

    private fun updateDateHeader() {
        val now = Date()
        val dayFormat = SimpleDateFormat("EEEE", Locale.ENGLISH)
        val dateFormat = SimpleDateFormat("EEE, MMM dd", Locale.ENGLISH)
        dayOfWeekText.text = dayFormat.format(now).uppercase(Locale.ENGLISH)
        dateText.text = dateFormat.format(now)
    }

    private fun loadInstalledApps() {
        val pm = packageManager
        val intent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }
        val resolved = pm.queryIntentActivities(intent, 0)
        allApps = resolved
            .filter { it.activityInfo.packageName != packageName }
            .map { info ->
                AppEntry(
                    label = info.loadLabel(pm).toString(),
                    packageName = info.activityInfo.packageName,
                    activityName = info.activityInfo.name,
                    icon = info.loadIcon(pm)
                )
            }
            .sortedBy { it.label.lowercase(Locale.getDefault()) }

        applyFilter(searchInput.text?.toString().orEmpty())
    }

    private fun applyFilter(rawQuery: String) {
        val query = rawQuery.trim().lowercase(Locale.getDefault())
        val filtered = if (query.isEmpty()) {
            val pinned = allApps.filter { it.packageName in pinnedPackages }
            pinned.ifEmpty { allApps }
        } else {
            allApps.filter { it.label.lowercase(Locale.getDefault()).contains(query) }
        }
        adapter.submitList(filtered)
    }

    private fun launchApp(app: AppEntry) {
        val launchIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
            component = ComponentName(app.packageName, app.activityName)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
        }
        runCatching { startActivity(launchIntent) }
    }

    private fun openAppInfo(app: AppEntry) {
        val infoIntent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package", app.packageName, null)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { startActivity(infoIntent) }
    }

    private fun toggleSearch() {
        if (searchInput.visibility == View.VISIBLE) {
            searchInput.text.clear()
            searchInput.visibility = View.GONE
            hideKeyboard()
            applyFilter("")
        } else {
            searchInput.visibility = View.VISIBLE
            searchInput.requestFocus()
            val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
            imm.showSoftInput(searchInput, InputMethodManager.SHOW_IMPLICIT)
        }
    }

    private fun hideKeyboard() {
        val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        imm.hideSoftInputFromWindow(searchInput.windowToken, 0)
    }

    private fun dp(value: Int): Int =
        TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value.toFloat(),
            resources.displayMetrics
        ).toInt()
}

private class AppListAdapter(
    private val onClick: (AppEntry) -> Unit,
    private val onLongClick: (AppEntry) -> Unit
) : RecyclerView.Adapter<AppListAdapter.AppViewHolder>() {

    private var items: List<AppEntry> = emptyList()

    private val monoWhiteFilter = ColorMatrixColorFilter(
        ColorMatrix(
            floatArrayOf(
                0f, 0f, 0f, 0f, 255f,
                0f, 0f, 0f, 0f, 255f,
                0f, 0f, 0f, 0f, 255f,
                0.30f, 0.59f, 0.11f, 0f, 0f
            )
        )
    )

    fun submitList(newItems: List<AppEntry>) {
        items = newItems
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): AppViewHolder {
        val density = parent.resources.displayMetrics.density
        val row = LinearLayout(parent.context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = RecyclerView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
            setPadding(0, (11 * density).toInt(), (8 * density).toInt(), (11 * density).toInt())
        }
        val iconView = ImageView(parent.context).apply {
            val size = (20 * density).toInt()
            layoutParams = LinearLayout.LayoutParams(size, size).apply {
                marginEnd = (14 * density).toInt()
            }
            scaleType = ImageView.ScaleType.FIT_CENTER
            colorFilter = monoWhiteFilter
        }
        val titleView = TextView(parent.context).apply {
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            maxLines = 1
        }
        row.addView(iconView)
        row.addView(titleView)
        return AppViewHolder(row, iconView, titleView)
    }

    override fun onBindViewHolder(holder: AppViewHolder, position: Int) {
        val item = items[position]
        holder.icon.setImageDrawable(item.icon.constantState?.newDrawable()?.mutate() ?: item.icon)
        holder.title.text = item.label
        holder.itemView.setOnClickListener { onClick(item) }
        holder.itemView.setOnLongClickListener {
            onLongClick(item)
            true
        }
    }

    override fun getItemCount(): Int = items.size

    class AppViewHolder(
        itemView: View,
        val icon: ImageView,
        val title: TextView
    ) : RecyclerView.ViewHolder(itemView)
}
