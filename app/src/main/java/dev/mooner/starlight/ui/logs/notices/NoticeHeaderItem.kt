package dev.mooner.starlight.ui.logs.notices

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.annotation.StringRes
import androidx.core.view.isVisible
import com.mikepenz.fastadapter.binding.AbstractBindingItem
import dev.mooner.starlight.ID_VIEW_ITEM_NOTICE_HEADER
import dev.mooner.starlight.databinding.ItemNoticeHeaderBinding
import dev.mooner.configdsl.R as SlR

/** What the notices of the card under it have in common. The [onSeeAll] button is there only for those that can be seen. */
internal class NoticeHeaderItem(
    @StringRes private val name: Int,
    private val isEmphasized: Boolean,
    private val onSeeAll: (() -> Unit)? = null,
) : AbstractBindingItem<ItemNoticeHeaderBinding>() {

    override var identifier: Long
        get() = name.toLong()
        set(_) {}

    override val type: Int
        get() = ID_VIEW_ITEM_NOTICE_HEADER

    override fun bindView(binding: ItemNoticeHeaderBinding, payloads: List<Any>) = with(binding) {
        name.setText(this@NoticeHeaderItem.name)
        name.setTextColor(root.context.getColor(if (isEmphasized) SlR.color.sl_text_gold else SlR.color.sl_text_2))
        seeAll.isVisible = onSeeAll != null
        seeAll.setOnClickListener { onSeeAll?.invoke() }
    }

    override fun createBinding(inflater: LayoutInflater, parent: ViewGroup?): ItemNoticeHeaderBinding =
        ItemNoticeHeaderBinding.inflate(inflater, parent, false)
}
