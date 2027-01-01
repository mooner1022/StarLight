/*
 * EditorAnnotationItem.kt created by Minki Moon(mooner1022) on 6/14/23, 5:58 PM
 * Copyright (c) mooner1022. all rights reserved.
 * This code is licensed under the GNU General Public License v3.0.
 */

package dev.mooner.starlight.ui.editor.drawer

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.ColorStateList
import android.view.LayoutInflater
import android.view.ViewGroup
import com.mikepenz.fastadapter.binding.AbstractBindingItem
import dev.mooner.configdsl.R as SlR
import dev.mooner.starlight.databinding.CardEditorAnnotationBinding

class EditorAnnotationItem private constructor(
    internal var annotation: EditorMessageFragment.Annotation
): AbstractBindingItem<CardEditorAnnotationBinding>() {

    override val type: Int = 0

    @SuppressLint("SetTextI18n")
    override fun bindView(binding: CardEditorAnnotationBinding, payloads: List<Any>) {
        super.bindView(binding, payloads)

        binding.apply {
            tvLineNumber.text        = "${annotation.row + 1}:${annotation.column + 1}"
            tvAnnotationMessage.text = annotation.text
            iconSeverity.setImageResource(getIconByType(annotation.type))
            iconSeverity.imageTintList = ColorStateList.valueOf(getColorByType(root.context, annotation.type))
        }
    }

    override fun createBinding(inflater: LayoutInflater, parent: ViewGroup?): CardEditorAnnotationBinding =
        CardEditorAnnotationBinding.inflate(inflater, parent, false)

    /** An error and a warning share the triangle, set apart by its color; anything else is a note. */
    private fun getIconByType(type: String): Int {
        return when(type) {
            "error", "warning" -> SlR.drawable.ic_sl_warning
            else               -> SlR.drawable.ic_sl_info
        }
    }

    private fun getColorByType(context: Context, type: String): Int {
        return context.getColor(
            when(type) {
                "error"   -> SlR.color.sl_danger
                "warning" -> SlR.color.sl_attn
                else      -> SlR.color.sl_info
            }
        )
    }

    companion object {

        internal fun withAnnotation(annotation: EditorMessageFragment.Annotation): EditorAnnotationItem =
            EditorAnnotationItem(annotation)
    }
}
