package org.fossify.voicerecorder.activities

import android.os.Bundle
import androidx.activity.OnBackPressedCallback
import org.fossify.voicerecorder.databinding.ActivityTrashBinding

/** Hosts the recycle bin list, opened from the overflow menu of the main screen. */
class TrashActivity : SimpleActivity() {
    override var isSearchBarEnabled = true

    private lateinit var binding: ActivityTrashBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityTrashBinding.inflate(layoutInflater)
        setContentView(binding.root)
        setupEdgeToEdge(padBottomSystem = listOf(binding.trashContent))

        binding.trashMenu.setupMenu()
        binding.trashMenu.toggleHideOnScroll(false)
        binding.trashMenu.onSearchTextChangedListener = { text ->
            binding.trashPage.root.onSearchTextChanged(text)
        }

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (binding.trashMenu.isSearchOpen) {
                    binding.trashMenu.closeSearch()
                } else {
                    isEnabled = false
                    onBackPressedDispatcher.onBackPressed()
                }
            }
        })
    }

    override fun onResume() {
        super.onResume()
        binding.trashMenu.updateColors()
        binding.trashPage.root.onResume()
    }

    override fun onPause() {
        super.onPause()
        binding.trashPage.root.finishActMode()
    }

    override fun onDestroy() {
        super.onDestroy()
        binding.trashPage.root.onDestroy()
    }
}
