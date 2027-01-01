/*
 * FileTreeFragment.kt created by Minki Moon(mooner1022) on 23. 1. 12. 오후 8:23
 * Copyright (c) mooner1022. all rights reserved.
 * This code is licensed under the GNU General Public License v3.0.
 */

package dev.mooner.starlight.ui.editor.drawer

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.appcompat.widget.TooltipCompat
import androidx.core.view.GravityCompat
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import dev.mooner.starlight.R
import dev.mooner.starlight.databinding.FragmentFileTreeBinding
import dev.mooner.starlight.plugincore.utils.getStarLightDirectory
import dev.mooner.starlight.ui.editor.DefaultEditorActivity
import dev.mooner.starlight.utils.showNewFileDialog
import dev.mooner.starlight.utils.toFile
import java.io.File
import kotlin.properties.Delegates.notNull

class FileTreeFragment : Fragment() {

    private var _binding: FragmentFileTreeBinding? = null
    private val binding get() = _binding!!

    private var parent: File by notNull()
    private var mainScript: String? = null
    private var treeAdapter: FileTreeAdapter by notNull()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        parent = arguments?.getString(ARG_FILE_PATH)?.toFile() ?: getStarLightDirectory()
        mainScript = arguments?.getString(ARG_MAIN_SCRIPT)

        val activity = requireActivity()
        val isEditor = activity is DefaultEditorActivity

        val lockedFiles = mainScript
            ?.let { LOCKED_FILE_NAMES + it }
            ?: LOCKED_FILE_NAMES
        treeAdapter = if (isEditor)
            FileTreeAdapter(activity, lifecycleScope, parent, lockedFiles) { file ->
                activity.apply {
                    openFile(file)
                    closeDrawer(GravityCompat.START, true)
                }
            }
        else
            FileTreeAdapter(activity, lifecycleScope, parent, lockedFiles) {}
        treeAdapter.currentFile = (activity as? DefaultEditorActivity)?.currentFile
    }

    override fun onGetLayoutInflater(savedInstanceState: Bundle?): LayoutInflater =
        editorThemedInflater(super.onGetLayoutInflater(savedInstanceState))

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentFileTreeBinding.inflate(inflater, container, false)

        binding.rvFileTree.apply {
            adapter = treeAdapter
            itemAnimator = null
            // The tree scrolls inside its rounded panel and is cut at the panel's edge.
            (this.parent as View).clipToOutline = true
        }

        binding.buttonNewFile.setOnClickListener {
            requireActivity().showNewFileDialog(parent, onFileCreated = treeAdapter::onFileCreated)
        }
        binding.buttonNewFolder.setOnClickListener {
            requireActivity().showNewFileDialog(parent, directory = true, onFileCreated = treeAdapter::onFileCreated)
        }
        binding.buttonCollapseAll.setOnClickListener {
            treeAdapter.collapseAll()
        }
        for (button in listOf(binding.buttonNewFile, binding.buttonNewFolder, binding.buttonCollapseAll))
            TooltipCompat.setTooltipText(button, button.contentDescription)

        treeAdapter.onTreeChanged = ::updateSummary
        treeAdapter.requestUpdate()

        return binding.root
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    private fun updateSummary() {
        val binding = _binding ?: return
        val files = treeAdapter.fileCount
        val folders = treeAdapter.directoryCount
        binding.textFilesSummary.text = listOf(
            resources.getQuantityString(R.plurals.editor_file_count, files, files),
            resources.getQuantityString(R.plurals.editor_folder_count, folders, folders),
        ).joinToString(" · ")
    }

    fun refresh(currentFile: File?) {
        treeAdapter.currentFile = currentFile
        // What is shown at once, as the folder may take a while to read.
        treeAdapter.notifyItemRangeChanged(0, treeAdapter.itemCount)
        treeAdapter.requestUpdate()
    }

    companion object {

        private const val ARG_MAIN_SCRIPT = "mainScript"
        private const val ARG_FILE_PATH   = "filePath"

        private val LOCKED_FILE_NAMES = setOf(
            "project.json",
            "config.json",
        )

        fun newInstance(rootPath: String, mainScript: String? = null) =
            FileTreeFragment().apply {
                arguments = Bundle().apply {
                    putString(ARG_FILE_PATH, rootPath)
                    mainScript?.let { putString(ARG_MAIN_SCRIPT, it) }
                }
            }
    }
}