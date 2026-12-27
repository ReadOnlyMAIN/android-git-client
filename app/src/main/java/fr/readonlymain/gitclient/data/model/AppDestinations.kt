package fr.readonlymain.gitclient.data.model

import androidx.annotation.StringRes
import androidx.annotation.DrawableRes
import fr.readonlymain.gitclient.R

enum class AppDestinations(
    val label: String,
    @StringRes val title: Int,
    @DrawableRes val selectedIcon: Int,
    @DrawableRes val unselectedIcon: Int
) {
    WORKSPACE(
        "Workspace",
        R.string.destination_workspace,
        R.drawable.ic_filled_table_restaurant,
        R.drawable.ic_outlined_table_restaurant
    ),
    REPOSITORIES(
        "Repositories",
        R.string.destination_repositories,
        R.drawable.ic_filled_inventory_2,
        R.drawable.ic_outlined_inventory_2
    ),
    SETTINGS("Settings",
        R.string.destination_settings, R.drawable.ic_filled_settings, R.drawable.ic_outlined_settings),
}