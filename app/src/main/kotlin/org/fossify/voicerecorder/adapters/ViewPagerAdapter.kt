package org.fossify.voicerecorder.adapters

import android.util.SparseArray
import android.view.View
import android.view.ViewGroup
import androidx.viewpager.widget.PagerAdapter
import org.fossify.voicerecorder.R
import org.fossify.voicerecorder.activities.SimpleActivity
import org.fossify.voicerecorder.fragments.MyViewPagerFragment
import org.fossify.voicerecorder.fragments.PlayerFragment
import org.fossify.voicerecorder.fragments.TrashFragment

class ViewPagerAdapter(
    private val activity: SimpleActivity,
    val showRecycleBin: Boolean
) : PagerAdapter() {
    companion object {
        const val LEADS_PAGE = 1
        const val PLAYER_PAGE = 2
        const val TRASH_PAGE = 3
        const val PAGE_COUNT = 3
        const val PAGE_COUNT_WITH_RECYCLE_BIN = 4
    }

    private val fragments = SparseArray<MyViewPagerFragment>()

    override fun instantiateItem(container: ViewGroup, position: Int): Any {
        val layout = when (position) {
            0 -> R.layout.fragment_recorder
            1 -> R.layout.fragment_leads
            2 -> R.layout.fragment_player
            3 -> R.layout.fragment_trash
            else -> throw IllegalArgumentException("Invalid position. Count = $count, requested position = $position")
        }

        val view = activity.layoutInflater.inflate(layout, container, false)
        container.addView(view)

        fragments.put(position, view as MyViewPagerFragment)
        return view
    }

    override fun destroyItem(container: ViewGroup, position: Int, item: Any) {
        container.removeView(item as View)
    }

    override fun getCount() = if (showRecycleBin) PAGE_COUNT_WITH_RECYCLE_BIN else PAGE_COUNT

    override fun isViewFromObject(view: View, item: Any) = view == item

    fun onResume() {
        for (i in 0 until fragments.size()) {
            fragments[i].onResume()
        }
    }

    fun onDestroy() {
        for (i in 0 until fragments.size()) {
            fragments[i].onDestroy()
        }
    }

    fun finishActMode() {
        (fragments[PLAYER_PAGE] as? PlayerFragment)?.finishActMode()
        if (showRecycleBin) {
            (fragments[TRASH_PAGE] as? TrashFragment)?.finishActMode()
        }
    }

    fun searchTextChanged(text: String) {
        (fragments[PLAYER_PAGE] as? PlayerFragment)?.onSearchTextChanged(text)
        if (showRecycleBin) {
            (fragments[TRASH_PAGE] as? TrashFragment)?.onSearchTextChanged(text)
        }
    }
}
