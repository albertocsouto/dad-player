package com.dadplayer.ui

import android.content.SharedPreferences
import androidx.compose.foundation.layout.Box
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.automirrored.rounded.ViewList
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.core.content.edit
import com.dadplayer.R
import com.dadplayer.library.Sort
import com.dadplayer.ui.design.AppMenu
import com.dadplayer.ui.design.IconAction
import com.dadplayer.ui.design.MenuOption

data class Order(val sort: Sort, val reversed: Boolean)

/** How a view is sorted, saved between sessions. Picking the current criterion again reverses it. */
class SortState(private val prefs: SharedPreferences, private val key: String) {
    var order by mutableStateOf(
        Order(
            Sort.entries.firstOrNull { it.name == prefs.getString(key, null) } ?: Sort.TITLE,
            prefs.getBoolean("$key.reversed", false),
        ),
    )
        private set

    fun pick(choice: Sort) {
        order = Order(choice, reversed = choice == order.sort && !order.reversed)
        prefs.edit {
            putString(key, choice.name)
            putBoolean("$key.reversed", order.reversed)
        }
    }
}

/** Whether albums are shown as a grid or as a list, saved between sessions. */
class AlbumView(private val prefs: SharedPreferences) {
    var list by mutableStateOf(prefs.getBoolean("albums.list", false))
        private set

    fun toggle() {
        list = !list
        prefs.edit { putBoolean("albums.list", list) }
    }
}

private fun Sort.title() = when (this) {
    Sort.TITLE -> R.string.by_title
    Sort.ARTIST -> R.string.by_artist
    Sort.YEAR -> R.string.by_year
}

private fun Sort.direction(reversed: Boolean) = when {
    this == Sort.YEAR -> if (reversed) R.string.oldest_first else R.string.newest_first
    else -> if (reversed) R.string.z_to_a else R.string.a_to_z
}

/** The menu to sort a view and, with [view], to switch between grid and list. */
@Composable
fun OrderMenu(state: SortState, view: AlbumView? = null) {
    var menu by remember { mutableStateOf(false) }
    Box {
        IconAction(Icons.AutoMirrored.Rounded.Sort, stringResource(R.string.order)) { menu = true }
        AppMenu(expanded = menu, onDismiss = { menu = false }) {
            Sort.entries.forEach { sort ->
                SortOption(sort, state.order) {
                    menu = false
                    state.pick(sort)
                }
            }
            if (view != null) {
                HorizontalDivider()
                ViewOption(view, onDismiss = { menu = false })
            }
        }
    }
}

@Composable
private fun SortOption(sort: Sort, order: Order, onPick: () -> Unit) {
    val isChosen = order.sort == sort
    val title = stringResource(sort.title())
    val titleWithDirection = stringResource(R.string.order_chosen, title, stringResource(sort.direction(order.reversed)))
    val check: @Composable () -> Unit = { Icon(Icons.Rounded.Check, contentDescription = stringResource(R.string.order_chosen_hint)) }
    MenuOption(
        label = if (isChosen) titleWithDirection else title,
        isChosen = isChosen,
        trailing = check.takeIf { isChosen },
        onClick = onPick,
    )
}

@Composable
private fun ViewOption(view: AlbumView, onDismiss: () -> Unit) = MenuOption(
    label = stringResource(if (view.list) R.string.view_as_grid else R.string.view_as_list),
    leading = { Icon(if (view.list) Icons.Rounded.GridView else Icons.AutoMirrored.Rounded.ViewList, contentDescription = null) },
) {
    onDismiss()
    view.toggle()
}
