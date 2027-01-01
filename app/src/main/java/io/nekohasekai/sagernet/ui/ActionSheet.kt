package io.nekohasekai.sagernet.ui

import android.content.Context
import io.nekohasekai.sagernet.database.TestPair
import io.nekohasekai.sagernet.database.ViewParts
import android.graphics.Typeface
import android.text.InputType
import android.view.Gravity
import android.view.ViewGroup
import android.widget.*
import android.view.View
import androidx.fragment.app.Fragment
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ViewModel
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.button.MaterialButton
import com.google.android.material.checkbox.MaterialCheckBox
import io.nekohasekai.sagernet.ui.appearance.px

/** 标题和动作固定，内容滚动。选择项只写本次草稿。 */
internal class ActionSheet(val context: Context, title: String) {
    private var discard: (() -> Boolean)? = null
    var onDismiss: (() -> Unit)? = null
    val dialog: BottomSheetDialog = object : BottomSheetDialog(context) {
        override fun cancel() {
            if (isShowing && discard?.invoke() == true) {
                behavior.state = BottomSheetBehavior.STATE_EXPANDED
                MaterialAlertDialogBuilder(context).setTitle("放弃本次修改？")
                    .setMessage("未保存的草稿将丢失。")
                    .setNegativeButton("继续编辑",null)
                    .setPositiveButton("放弃草稿") { _,_ -> close() }.show()
            } else super.cancel()
        }
    }
    private val inputs = mutableListOf<View>()
    private val scroll = ScrollView(context)
    private var baseline: List<String>? = null
    private var beforeClose: (() -> Unit)? = null
    private val skipped = mutableSetOf<View>()
    fun transient(view: View) { skipped.add(view) }
    private fun values() = inputs.map {
        when {
            it in skipped -> ""
            it is EditText -> it.text.toString()
            it is Spinner -> it.selectedItemPosition.toString()
            it is CompoundButton -> it.isChecked.toString()
            else -> ""
        }
    }

    /** 只在内存保留可编辑控件。不会恢复点击、确认、任务或一次性直连选择。 */
    fun retain(owner: Fragment, memory: EditorMemory, draft: EditorDraft, warn: Boolean = true,
               onRestore: () -> Unit = {}, onSave: () -> Unit = {}) {
        val initial = values()
        baseline = draft.initial ?: initial
        if (draft.values.size == inputs.size) inputs.forEachIndexed { i, v ->
            if (v !in skipped) {
                val value = draft.values[i]
                when (v) {
                    is EditText -> v.setText(value)
                    is Spinner -> value.toIntOrNull()?.takeIf { it in 0 until v.count }?.let { v.setSelection(it) }
                    is CompoundButton -> v.isChecked = value.toBoolean()
                }
            }
        }
        onRestore()
        scroll.post { scroll.scrollTo(0,draft.scroll) }
        if (warn) discard = { values() != baseline || draft.dirty }
        beforeClose = {
            if (owner.activity?.isChangingConfigurations == true && dialog.isShowing) {
                draft.initial = baseline
                draft.values = values()
                draft.scroll = scroll.scrollY
                onSave()
                memory.pending = draft
            }
        }
    }

    fun bind(owner: Fragment): ActionSheet {
        val lifecycle = owner.viewLifecycleOwner.lifecycle
        val watcher = object : DefaultLifecycleObserver {
            override fun onDestroy(owner: LifecycleOwner) {
                beforeClose?.invoke()
                close()
            }
        }
        lifecycle.addObserver(watcher)
        dialog.setOnDismissListener { lifecycle.removeObserver(watcher); onDismiss?.invoke() }
        return this
    }
    private val root = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
    val body = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(px(18),px(4),px(18),px(8))
    }
    private val actions = LinearLayout(context).apply {
        gravity = Gravity.END
        setPadding(px(10),px(4),px(10),px(8))
    }
    init {
        root.addView(TextView(context).apply {
            text = title
            maxLines = 2
            ellipsize = android.text.TextUtils.TruncateAt.END
            textSize = if (resources.configuration.screenHeightDp < 500) 16f else 19f
            setTypeface(null,Typeface.BOLD)
            setPadding(px(18),px(16),px(18),px(10))
            accessibilityLiveRegion = TextView.ACCESSIBILITY_LIVE_REGION_POLITE
        })
        scroll.addView(body)
        root.addView(scroll,LinearLayout.LayoutParams(-1,0,1f))
        root.addView(actions)
        dialog.setOnKeyListener { _,key,event ->
            if (key == android.view.KeyEvent.KEYCODE_BACK && discard?.invoke() == true) {
                if (event.action == android.view.KeyEvent.ACTION_UP) dialog.cancel()
                true
            } else false
        }
        dialog.setContentView(root,ViewGroup.LayoutParams(-1,-1))
        dialog.setOnShowListener {
            val parent = root.parent as ViewGroup
            parent.layoutParams = parent.layoutParams.apply { height = ViewGroup.LayoutParams.MATCH_PARENT }
            dialog.behavior.state = BottomSheetBehavior.STATE_EXPANDED
            dialog.behavior.skipCollapsed = true
        }
    }
    fun label(value: String, heading: Boolean = false) = TextView(context).apply {
        text = value
        textSize = if (heading) 16f else 14f
        if (heading) setTypeface(null,Typeface.BOLD)
        setPadding(0,px(if (heading) 12 else 6),0,px(6))
        body.addView(this)
    }
    fun check(value: String, selected: Boolean = false) = MaterialCheckBox(context).apply {
        text = value
        inputs += this
        isChecked = selected
        minHeight = px(48)
        body.addView(this)
    }
    fun field(title: String, initial: String = "", number: Boolean = false): EditText {
        val name = label(title)
        return EditText(context).apply {
            id = android.view.View.generateViewId()
            inputs += this
            name.labelFor = id
            if (number) inputType = InputType.TYPE_CLASS_NUMBER
            setText(initial)
            setSingleLine()
            minHeight = px(48)
            body.addView(this)
        }
    }
    fun select(title: String, entries: List<String>, index: Int = 0): Spinner {
        val name = label(title)
        return Spinner(context).apply {
            id = android.view.View.generateViewId()
            inputs += this
            name.labelFor = id
            adapter = ArrayAdapter(context,android.R.layout.simple_spinner_dropdown_item,entries)
            setSelection(index.coerceIn(0,entries.lastIndex))
            minimumHeight = px(48)
            body.addView(this)
        }
    }
    fun button(title: String, click: () -> Unit) = MaterialButton(context,null,
        com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
        text = title
        isAllCaps = false
        minHeight = px(48)
        setOnClickListener { click() }
        body.addView(this)
    }
    fun action(title: String, primary: Boolean = true, click: () -> Unit): MaterialButton {
        val item = if (primary) MaterialButton(context) else MaterialButton(context,null,
            com.google.android.material.R.attr.materialButtonOutlinedStyle)
        return item.apply {
            text = title
            minHeight = px(48)
            isAllCaps = false
            setOnClickListener { click() }
            if (title == "取消") setOnClickListener { dialog.cancel() }
            actions.addView(this,LinearLayout.LayoutParams(0,-2,if (primary) 1.6f else 1f))
        }
    }
    fun clearBodyAfter(size: Int) {
        if (body.childCount > size) {
            inputs.removeAll { body.indexOfChild(it) >= size }
            body.removeViews(size,body.childCount-size)
        }
    }
    fun top() { scroll.scrollTo(0,0) }
    fun show() = dialog.show()
    fun close() = dialog.dismiss()
    fun hint(message: String) = Toast.makeText(context,message,Toast.LENGTH_SHORT).show()
}
internal fun EditText.value() = text.toString().trim()
internal fun EditText.number(min: Int = 0,max: Int = Int.MAX_VALUE): Int? {
    if (value().isEmpty()) return null
    val n = value().toIntOrNull()
    if (n == null || n !in min..max) {
        error = "请输入 $min 到 $max 之间的整数"
        requestFocus()
        throw IllegalArgumentException()
    }
    return n
}

/** 不经 SavedState、设置或备份。仅配置重建时交给同一 Fragment 的新视图。 */
internal class EditorMemory : ViewModel() {
    var pending: EditorDraft? = null
}
internal class EditorDraft(val kind: String, val binding: String, val sites: List<String>) {
    var values = emptyList<String>()
    var initial: List<String>? = null
    var dirty = false
    var scroll = 0
    var parts = ViewParts()
    var label: String? = null
    var old: SavedView? = null
    var groups = 1
    var order = emptyList<Int>()
    var node: Long? = null
    var target: String? = null
    var manual = emptySet<Long>()
    var excluded = emptySet<TestPair>()
    var retry: RetestRetry? = null
    var remainingChecks: Set<Pair<String,Check>> = emptySet()
    var review = false
    var page = 0
    var stamp: String? = null
}
