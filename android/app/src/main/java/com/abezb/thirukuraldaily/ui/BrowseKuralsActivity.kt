package com.abezb.thirukuraldaily.ui

import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.abezb.thirukuraldaily.R
import com.abezb.thirukuraldaily.data.KuralRepository
import com.abezb.thirukuraldaily.data.model.KuralModel
import kotlinx.coroutines.launch

/**
 * Hierarchical browser for all 1,330 Thirukkural couplets:
 * Paal -> Adhigaram -> Kural, plus instant search across all Kurals.
 */
class BrowseKuralsActivity : AppCompatActivity() {

    private lateinit var recyclerView: RecyclerView
    private lateinit var loadingView: ProgressBar
    private lateinit var titleText: TextView
    private lateinit var countText: TextView
    private lateinit var searchInput: EditText
    private lateinit var breadcrumbBar: LinearLayout

    private var allKurals: List<KuralModel> = emptyList()
    private var selectedPaal: String? = null
    private var selectedAdhigaramId: Int? = null
    private var searchQuery: String = ""

    private sealed class BrowseRow {
        data class PaalRow(
            val index: Int,
            val paal: String,
            val sectionEn: String,
            val adhigaramCount: Int,
            val kuralCount: Int
        ) : BrowseRow()

        data class AdhigaramRow(
            val adhigaramId: Int,
            val adhigaram: String,
            val chapterEn: String,
            val iyal: String,
            val kuralRange: String
        ) : BrowseRow()

        data class KuralRow(val kural: KuralModel) : BrowseRow()
    }

    private val adapter = BrowseAdapter(
        onPaalClick = { row ->
            selectedPaal = row.paal
            selectedAdhigaramId = null
            renderCurrentView()
        },
        onAdhigaramClick = { row ->
            selectedAdhigaramId = row.adhigaramId
            renderCurrentView()
        },
        onKuralClick = { kural ->
            startActivity(
                Intent(this, KuralDetailActivity::class.java)
                    .putExtra("kural_id", kural.id)
            )
        }
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_browse_kurals)

        recyclerView = findViewById(R.id.browse_recycler)
        loadingView = findViewById(R.id.browse_loading)
        titleText = findViewById(R.id.browse_title)
        countText = findViewById(R.id.browse_count)
        searchInput = findViewById(R.id.browse_search)
        breadcrumbBar = findViewById(R.id.browse_breadcrumb_bar)

        findViewById<Button>(R.id.btn_browse_back).setOnClickListener { handleStepBack() }
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                handleStepBack()
            }
        })

        recyclerView.layoutManager = LinearLayoutManager(this)
        recyclerView.adapter = adapter

        setupSearch()
        loadAllKurals()
    }

    private fun handleStepBack() {
        when {
            searchQuery.isNotEmpty() -> {
                searchInput.setText("")
            }
            selectedAdhigaramId != null -> {
                selectedAdhigaramId = null
                renderCurrentView()
            }
            selectedPaal != null -> {
                selectedPaal = null
                renderCurrentView()
            }
            else -> finish()
        }
    }

    private fun setupSearch() {
        searchInput.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                searchQuery = s?.toString()?.trim().orEmpty()
                renderCurrentView()
            }
            override fun afterTextChanged(s: Editable?) {}
        })
    }

    private fun loadAllKurals() {
        loadingView.visibility = View.VISIBLE
        lifecycleScope.launch {
            allKurals = KuralRepository(this@BrowseKuralsActivity).getAllKurals()
            loadingView.visibility = View.GONE
            renderCurrentView()
        }
    }

    private fun renderCurrentView() {
        updateBreadcrumbs()
        val q = searchQuery.lowercase()
        if (q.isNotEmpty()) {
            val numQuery = q.toIntOrNull()
            val matches = if (numQuery != null) {
                allKurals
                    .filter { it.id == numQuery || it.id.toString().startsWith(q) }
                    .sortedBy { if (it.id == numQuery) 0 else it.id }
            } else {
                allKurals.filter { kural ->
                    kural.kuralLine1.lowercase().contains(q) ||
                        kural.kuralLine2.lowercase().contains(q) ||
                        kural.adhigaram.lowercase().contains(q) ||
                        kural.athigaram.lowercase().contains(q) ||
                        kural.couplet.lowercase().contains(q) ||
                        kural.transliteration.lowercase().contains(q)
                }
            }.map { BrowseRow.KuralRow(it) }
            titleText.text = "Search Results"
            countText.text = "${matches.size}"
            adapter.submitList(matches)
            return
        }

        val paal = selectedPaal
        val adhigaramId = selectedAdhigaramId

        when {
            paal == null -> {
                titleText.text = "திருக்குறள் · Paal"
                val paalGroups = allKurals.groupBy { it.paal }
                val rows = paalGroups.entries.mapIndexed { idx, (paalName, list) ->
                    val first = list.first()
                    val adhCount = list.map { it.adhigaramId }.distinct().size
                    BrowseRow.PaalRow(
                        index = idx + 1,
                        paal = paalName,
                        sectionEn = first.section,
                        adhigaramCount = adhCount,
                        kuralCount = list.size
                    )
                }
                countText.text = "${rows.size}"
                adapter.submitList(rows)
            }
            adhigaramId == null -> {
                titleText.text = paal
                val inPaal = allKurals.filter { it.paal == paal }
                val rows = inPaal.groupBy { it.adhigaramId }.entries
                    .sortedBy { it.key }
                    .map { (id, list) ->
                        val first = list.first()
                        val minId = list.minOf { it.id }
                        val maxId = list.maxOf { it.id }
                        BrowseRow.AdhigaramRow(
                            adhigaramId = id,
                            adhigaram = first.adhigaram,
                            chapterEn = first.chapter,
                            iyal = first.iyal,
                            kuralRange = "$minId–$maxId"
                        )
                    }
                countText.text = "${rows.size}"
                adapter.submitList(rows)
            }
            else -> {
                val kurals = allKurals.filter { it.paal == paal && it.adhigaramId == adhigaramId }
                titleText.text = kurals.firstOrNull()?.adhigaram ?: "Kurals"
                countText.text = "${kurals.size}"
                adapter.submitList(kurals.map { BrowseRow.KuralRow(it) })
            }
        }
        recyclerView.scrollToPosition(0)
    }

    private fun updateBreadcrumbs() {
        breadcrumbBar.removeAllViews()
        val density = resources.displayMetrics.density

        fun addCrumb(label: String, isActive: Boolean, onClick: (() -> Unit)?) {
            val view = TextView(this).apply {
                text = label
                textSize = 12f
                setTextColor(if (isActive) Color.parseColor("#0F0F0F") else Color.parseColor("#A0A0A0"))
                setPadding(
                    (12 * density).toInt(),
                    (6 * density).toInt(),
                    (12 * density).toInt(),
                    (6 * density).toInt()
                )
                background = GradientDrawable().apply {
                    setColor(if (isActive) Color.parseColor("#F5F5F5") else Color.parseColor("#171717"))
                    setStroke(1, Color.parseColor(if (isActive) "#F5F5F5" else "#2A2A2A"))
                    cornerRadius = 16f * density
                }
                if (onClick != null) setOnClickListener { onClick() }
            }
            breadcrumbBar.addView(view)
        }

        fun addSeparator() {
            val sep = TextView(this).apply {
                text = "›"
                textSize = 13f
                setTextColor(Color.parseColor("#505050"))
                setPadding((8 * density).toInt(), 0, (8 * density).toInt(), 0)
            }
            breadcrumbBar.addView(sep)
        }

        val paal = selectedPaal
        val adhId = selectedAdhigaramId

        addCrumb("Paal", paal == null && searchQuery.isEmpty()) {
            selectedPaal = null
            selectedAdhigaramId = null
            searchInput.setText("")
            renderCurrentView()
        }

        if (paal != null && searchQuery.isEmpty()) {
            addSeparator()
            addCrumb(paal, adhId == null) {
                selectedAdhigaramId = null
                renderCurrentView()
            }
        }

        if (paal != null && adhId != null && searchQuery.isEmpty()) {
            val adhName = allKurals.firstOrNull { it.adhigaramId == adhId }?.adhigaram ?: "Adhigaram $adhId"
            addSeparator()
            addCrumb(adhName, true, null)
        }
    }

    private class BrowseAdapter(
        private val onPaalClick: (BrowseRow.PaalRow) -> Unit,
        private val onAdhigaramClick: (BrowseRow.AdhigaramRow) -> Unit,
        private val onKuralClick: (KuralModel) -> Unit
    ) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

        private var items: List<BrowseRow> = emptyList()

        fun submitList(newItems: List<BrowseRow>) {
            items = newItems
            notifyDataSetChanged()
        }

        override fun getItemViewType(position: Int): Int = when (items[position]) {
            is BrowseRow.PaalRow, is BrowseRow.AdhigaramRow -> TYPE_GROUP
            is BrowseRow.KuralRow -> TYPE_KURAL
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
            val inflater = LayoutInflater.from(parent.context)
            return if (viewType == TYPE_GROUP) {
                GroupViewHolder(inflater.inflate(R.layout.item_browse_group, parent, false))
            } else {
                KuralViewHolder(inflater.inflate(R.layout.item_kural_browse, parent, false))
            }
        }

        override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
            when (val row = items[position]) {
                is BrowseRow.PaalRow -> (holder as GroupViewHolder).bindPaal(row, onPaalClick)
                is BrowseRow.AdhigaramRow -> (holder as GroupViewHolder).bindAdhigaram(row, onAdhigaramClick)
                is BrowseRow.KuralRow -> (holder as KuralViewHolder).bind(row.kural, onKuralClick)
            }
        }

        override fun getItemCount(): Int = items.size

        class GroupViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
            private val indexView: TextView = itemView.findViewById(R.id.group_index)
            private val titleView: TextView = itemView.findViewById(R.id.group_title)
            private val subtitleView: TextView = itemView.findViewById(R.id.group_subtitle)
            private val metaView: TextView = itemView.findViewById(R.id.group_meta)

            fun bindPaal(row: BrowseRow.PaalRow, onClick: (BrowseRow.PaalRow) -> Unit) {
                indexView.text = "${row.index}"
                titleView.text = row.paal
                subtitleView.text = row.sectionEn
                metaView.text = "${row.adhigaramCount} ch · ${row.kuralCount} ›"
                itemView.setOnClickListener { onClick(row) }
            }

            fun bindAdhigaram(row: BrowseRow.AdhigaramRow, onClick: (BrowseRow.AdhigaramRow) -> Unit) {
                indexView.text = "${row.adhigaramId}"
                titleView.text = row.adhigaram
                subtitleView.text = "${row.chapterEn} · ${row.iyal}"
                metaView.text = "${row.kuralRange} ›"
                itemView.setOnClickListener { onClick(row) }
            }
        }

        class KuralViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
            private val numView: TextView = itemView.findViewById(R.id.item_kural_num)
            private val breadcrumbView: TextView = itemView.findViewById(R.id.item_kural_breadcrumb)
            private val line1View: TextView = itemView.findViewById(R.id.item_kural_line1)
            private val line2View: TextView = itemView.findViewById(R.id.item_kural_line2)
            private val coupletView: TextView = itemView.findViewById(R.id.item_kural_couplet)

            fun bind(kural: KuralModel, onClick: (KuralModel) -> Unit) {
                numView.text = "குறள் ${kural.id}"
                breadcrumbView.text = kural.breadcrumb()
                line1View.text = kural.kuralLine1
                line2View.text = kural.kuralLine2
                coupletView.text = kural.couplet
                fitUniformTwoLineSize(line1View, line2View, maxSp = 14f, minSp = 9f)
                itemView.setOnClickListener { onClick(kural) }
            }
        }

        companion object {
            private const val TYPE_GROUP = 0
            private const val TYPE_KURAL = 1
        }
    }
}
