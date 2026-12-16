package com.example.launcherios

import android.view.LayoutInflater
import android.view.ViewGroup
import android.view.View
import android.widget.GridLayout
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView

/** Satu halaman = satu GridLayout berisi ikon aplikasi (4 kolom). */
class PageAdapter(
    private val pages: List<List<AppInfo>>,
    private val topPad: Int,
    private val onClick: (AppInfo, View) -> Unit,
    private val onLongClick: (AppInfo, View) -> Unit
) : RecyclerView.Adapter<PageAdapter.VH>() {

    class VH(val grid: GridLayout) : RecyclerView.ViewHolder(grid)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val density = parent.resources.displayMetrics.density
        val grid = GridLayout(parent.context).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            columnCount = 4
            val side = (12 * density).toInt()
            setPadding(side, topPad, side, 0)
        }
        return VH(grid)
    }

    override fun onBindViewHolder(holder: VH, position: Int) {
        val grid = holder.grid
        grid.removeAllViews()
        val inflater = LayoutInflater.from(grid.context)

        pages[position].forEach { app ->
            val item = inflater.inflate(R.layout.item_app, grid, false)
            val icon = item.findViewById<ImageView>(R.id.appIcon)
            icon.setImageBitmap(app.icon)
            item.findViewById<TextView>(R.id.appLabel).text = app.label

            item.layoutParams = GridLayout.LayoutParams(
                GridLayout.spec(GridLayout.UNDEFINED),
                GridLayout.spec(GridLayout.UNDEFINED, 1f)
            ).apply { width = 0 }

            IosStyle.pressEffect(item)
            item.setOnClickListener { onClick(app, icon) }
            item.setOnLongClickListener {
                onLongClick(app, item)
                true
            }
            grid.addView(item)
        }
    }

    override fun getItemCount(): Int = pages.size
}
