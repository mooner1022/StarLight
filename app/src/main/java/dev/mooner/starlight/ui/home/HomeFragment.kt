/*
 * HomeFragment.kt created by Minki Moon(mooner1022)
 * Copyright (c) mooner1022. all rights reserved.
 * This code is licensed under the GNU General Public License v3.0.
 */


package dev.mooner.starlight.ui.home

import android.graphics.Rect
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.activity.OnBackPressedCallback
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import dev.mooner.configdsl.ConfigStructure
import dev.mooner.configdsl.config
import dev.mooner.configdsl.options.button
import dev.mooner.peekalert.PeekAlert
import dev.mooner.starlight.R
import dev.mooner.starlight.databinding.FragmentHomeBinding
import dev.mooner.starlight.databinding.ViewHomeEditBarBinding
import dev.mooner.starlight.plugincore.Session
import dev.mooner.starlight.plugincore.logger.LoggerFactory
import dev.mooner.starlight.plugincore.translation.Locale
import dev.mooner.starlight.plugincore.translation.translate
import dev.mooner.starlight.plugincore.utils.infoTranslated
import dev.mooner.starlight.plugincore.widget.WidgetController
import dev.mooner.starlight.plugincore.widget.WidgetDefinition
import dev.mooner.starlight.plugincore.widget.WidgetInfo
import dev.mooner.starlight.plugincore.widget.WidgetLayout
import dev.mooner.starlight.plugincore.widget.WidgetPlacement
import dev.mooner.starlight.plugincore.widget.WidgetSpan
import dev.mooner.starlight.ui.common.Sheet
import dev.mooner.starlight.ui.common.showSheet
import dev.mooner.starlight.ui.main.PageBarHost
import dev.mooner.starlight.utils.LAYOUT_TABLET
import dev.mooner.starlight.utils.callPlugin
import dev.mooner.starlight.utils.configStruct
import dev.mooner.starlight.utils.createSimplePeek
import dev.mooner.starlight.utils.getColorCompat
import dev.mooner.starlight.utils.isDevMode
import dev.mooner.starlight.utils.layoutMode
import dev.mooner.configdsl.R as SlR
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonElement
import java.util.UUID

class HomeFragment : Fragment(), WidgetGridLayout.Listener {

    private val logger = LoggerFactory.logger {  }

    private var _binding: FragmentHomeBinding? = null
    private val binding get() = _binding!!
    private lateinit var editBar: ViewHomeEditBarBinding

    private val widgets: MutableMap<View, HomeWidget> = hashMapOf()
    private val hiddenPlacements: MutableList<WidgetPlacement> = arrayListOf()
    private var isLayoutDirty = false

    private val exitEditCallback = object : OnBackPressedCallback(false) {
        override fun handleOnBackPressed() =
            exitEditMode()
    }

    private class HomeWidget(
        val instanceId: String,
        val definition: WidgetDefinition,
        val card: View,
        val container: FrameLayout,
        var controller: WidgetController?,
        var settings: Map<String, JsonElement>,
    )

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentHomeBinding.inflate(inflater, container, false)
        editBar = ViewHomeEditBarBinding.inflate(inflater)

        binding.widgetGrid.apply {
            columns = if (requireContext().layoutMode == LAYOUT_TABLET) TABLET_COLUMNS else DEFAULT_COLUMNS
            cellHeight = resources.getDimensionPixelSize(R.dimen.widget_cell_height)
            gap = resources.getDimensionPixelSize(R.dimen.widget_spacing)
            listener = this@HomeFragment
        }
        editBar.apply {
            buttonEditAdd.setOnClickListener { showAddWidgetSheet() }
            buttonEditRemove.setOnClickListener { binding.widgetGrid.selected?.let(::removeWidget) }
            buttonEditSettings.setOnClickListener { binding.widgetGrid.selected?.let(::showWidgetSettings) }
            buttonEditDone.setOnClickListener { exitEditMode() }
        }
        binding.apply {
            buttonEmptyAdd.setOnClickListener {
                enterEditMode()
                showAddWidgetSheet()
            }
            textEditHint.setOnClickListener { enterEditMode() }
            widgetContent.setOnClickListener {
                if (widgetGrid.isEditing)
                    exitEditMode()
            }
        }
        requireActivity().onBackPressedDispatcher.addCallback(viewLifecycleOwner, exitEditCallback)

        loadWidgets()

        return binding.root
    }

    private fun loadWidgets() {
        for (placement in HomeLayoutStore.load().items) {
            val definition = Session.widgetManager.getDefinition(placement.widgetId)
            if (definition == null || (definition.isDevOnly && !isDevMode)) {
                if (definition == null)
                    logger.infoTranslated {
                        Locale.ENGLISH { "Skipping unknown widget: ${placement.widgetId}" }
                        Locale.KOREAN  { "알 수 없는 위젯 ${placement.widgetId} 의 초기화 건너뜀" }
                    }
                hiddenPlacements += placement
                continue
            }
            addWidget(placement.instanceId, definition, placement.span, placement.settings)
        }
        updateEmptyState()
    }

    private fun addWidget(
        instanceId: String,
        definition: WidgetDefinition,
        span: WidgetSpan?,
        settings: Map<String, JsonElement> = emptyMap(),
        index: Int = binding.widgetGrid.widgets.size,
    ): View {
        val grid = binding.widgetGrid
        val card = layoutInflater.inflate(R.layout.card_widget_grid, grid, false)
        val container = card.findViewById<FrameLayout>(R.id.view)
        // A widget of a plugin may fail as it is made. Its card then says so, as when it fails later: left to throw,
        // it would take the home tab down each time it opens, since the layout it is in is saved.
        var failure: Throwable? = null
        val controller = callPlugin({ failure = it }) { definition.newController() }
        val widget = HomeWidget(instanceId, definition, card, container, controller, settings)
        widgets[card] = widget
        grid.addWidget(card, definition.spanSpec, span, definition.isAutoHeight, index)

        if (controller == null) {
            showWidgetFailure(widget, failure ?: IllegalStateException("The widget has no controller"))
            return card
        }
        controller.apply {
            onError = { e -> card.post { onWidgetError(widget, e) } }
            create(container, definition.spanSpec.resolve(span, grid.columns), isPreview = false, settings = settings)
            attach(viewLifecycleOwner.lifecycle)
        }
        return card
    }

    private fun removeWidget(card: View) {
        val widget = widgets.remove(card) ?: return
        val grid = binding.widgetGrid
        val index = grid.widgets.indexOf(card)
        val span = grid.spanOf(card)
        widget.controller?.destroy()
        grid.removeWidget(card)
        updateEmptyState()
        saveLayout()
        offerUndo(widget, span, index)
    }

    /** Offers for a while to put [widget] back where it was: what removes it is right under the thumb. */
    private fun offerUndo(widget: HomeWidget, span: WidgetSpan?, index: Int) =
        createSimplePeek(text = getString(R.string.home_edit_removed, widget.definition.name)) {
            position = PeekAlert.Position.Bottom
            // Over the edit bar, which stays in reach. The alert takes its margin in dp.
            val clearance = resources.getDimension(R.dimen.shell_bar_clearance) / resources.displayMetrics.density
            margin = null to clearance.toInt()
            autoHideMillis = UNDO_MILLIS
            action(getString(R.string.home_edit_undo)) {
                setOnActionListener {
                    hide()
                    if (_binding == null)
                        return@setOnActionListener
                    val card = addWidget(widget.instanceId, widget.definition, span, widget.settings, index)
                    onWidgetAdded(card)
                }
            }
        }.peek()

    private fun onWidgetError(widget: HomeWidget, throwable: Throwable) {
        if (_binding == null || widgets[widget.card] !== widget)
            return
        val controller = widget.controller ?: return
        widget.controller = null
        controller.destroy()
        showWidgetFailure(widget, throwable)
    }

    /** Logs why [widget] failed and puts the error card in its place. */
    private fun showWidgetFailure(widget: HomeWidget, throwable: Throwable) {
        logger.error(throwable) {
            translate {
                Locale.ENGLISH { "Widget '${widget.definition.id}' failed: " }
                Locale.KOREAN  { "위젯 '${widget.definition.id}' 실행 중 오류 발생: " }
            }
        }
        widget.container.removeAllViews()
        layoutInflater.inflate(R.layout.widget_error, widget.container, true)
    }

    private fun saveLayout() {
        val grid = binding.widgetGrid
        val items = grid.widgets.mapNotNull { card ->
            widgets[card]?.let { widget ->
                WidgetPlacement(widget.instanceId, widget.definition.id, grid.spanOf(card), widget.settings)
            }
        }
        HomeLayoutStore.save(WidgetLayout(items = items + hiddenPlacements))
        isLayoutDirty = false
    }

    private fun updateEmptyState() {
        val isEmpty = widgets.isEmpty()
        binding.emptyState.isVisible = isEmpty
        // Keeps its room while the widgets are edited, so that nothing moves under the finger that holds one.
        binding.textEditHint.visibility = when {
            isEmpty                      -> View.GONE
            binding.widgetGrid.isEditing -> View.INVISIBLE
            else                         -> View.VISIBLE
        }
    }

    private fun enterEditMode() {
        binding.widgetGrid.setEditing(true)
        onEditModeChanged()
    }

    private fun exitEditMode() {
        binding.widgetGrid.setEditing(false)
        onEditModeChanged()
        if (isLayoutDirty)
            saveLayout()
    }

    private fun onEditModeChanged() {
        val isEditing = binding.widgetGrid.isEditing
        exitEditCallback.isEnabled = isEditing
        (requireActivity() as PageBarHost).pageBar = editBar.root.takeIf { isEditing }
        updateEmptyState()
    }

    private fun showAddWidgetSheet() {
        lateinit var sheet: Sheet
        sheet = requireContext().showSheet {
            lifecycleOwner = viewLifecycleOwner
            title = getString(R.string.home_add_widget)
            icon = SlR.drawable.ic_sl_add
            configStruct(requireContext()) {
                struct(getAddWidgetStructure { sheet.dismiss() })
            }
        }
    }

    private fun showWidgetSettings(card: View) {
        val widget = widgets[card] ?: return
        // The form is the widget's own code.
        val form = callPlugin({ showWidgetFailure(widget, it) }) {
            widget.definition.createSettingsForm(widget.settings)
        } ?: return
        requireContext().showSheet {
            lifecycleOwner = viewLifecycleOwner
            title = widget.definition.name
            icon = SlR.drawable.ic_sl_settings
            configStruct(requireContext()) {
                struct(form.structure)
                data { form.data }
                onUpdate { _, id, _, jsonValue ->
                    val value = form.toValue(id, jsonValue) ?: return@onUpdate
                    withContext(Dispatchers.Main) { applySetting(widget, id, value) }
                }
            }
        }
    }

    private fun applySetting(widget: HomeWidget, id: String, value: JsonElement) {
        if (_binding == null || widgets[widget.card] !== widget)
            return
        widget.settings += (id to value)
        widget.controller?.updateSettings(widget.settings)
        saveLayout()
    }

    private fun getAddWidgetStructure(onDismiss: () -> Unit): ConfigStructure = config {
        val manager = Session.widgetManager
        val available = manager.getAllWidgetInfo().values.filter { info ->
            manager.getDefinition(info.id)?.let { !it.isDevOnly || isDevMode } == true
        }
        for ((category, infos) in available.groupBy(WidgetInfo::pluginName)) {
            category {
                id = UUID.randomUUID().toString()
                title = category
                textColor = requireContext().getColorCompat(SlR.color.sl_text_gold)
                items {
                    for (info in infos) {
                        val definition = manager.getDefinition(info.id) ?: continue
                        button {
                            id = info.id
                            title = definition.name
                            setOnClickListener { _ ->
                                onWidgetPicked(definition)
                                onDismiss()
                            }
                        }
                    }
                }
            }
        }
    }

    private fun onWidgetPicked(definition: WidgetDefinition) {
        if (_binding == null)
            return
        onWidgetAdded(addWidget(WidgetLayout.newInstanceId(), definition, span = null))
    }

    private fun onWidgetAdded(card: View) {
        if (binding.widgetGrid.isEditing)
            binding.widgetGrid.select(card)
        updateEmptyState()
        saveLayout()
        card.post {
            card.requestRectangleOnScreen(Rect(0, 0, card.width, card.height), false)
        }
    }

    override fun onEditModeRequested(view: View) =
        onEditModeChanged()

    override fun onSelectionChanged(view: View?) {
        editBar.buttonEditRemove.isVisible = view != null
        editBar.buttonEditSettings.isVisible = view?.let(widgets::get)?.definition?.hasSettings == true
    }

    override fun onSpanChanged(view: View, span: WidgetSpan) {
        val widget = widgets[view] ?: return
        widget.controller?.resize(widget.definition.spanSpec.resolve(span, binding.widgetGrid.columns))
        isLayoutDirty = true
    }

    override fun onOrderChanged() {
        isLayoutDirty = true
    }

    override fun onEmptyAreaTapped() =
        exitEditMode()

    override fun onPause() {
        if (binding.widgetGrid.isEditing)
            exitEditMode()
        super.onPause()
    }

    override fun onDestroyView() {
        if (isLayoutDirty)
            saveLayout()
        widgets.values.forEach { it.controller?.destroy() }
        widgets.clear()
        hiddenPlacements.clear()
        _binding = null
        super.onDestroyView()
    }

    private companion object {
        const val DEFAULT_COLUMNS = 4
        const val TABLET_COLUMNS = 8
        const val UNDO_MILLIS = 5000L
    }
}
