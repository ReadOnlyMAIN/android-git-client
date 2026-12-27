package fr.readonlymain.gitclient.data.model

import android.content.res.Resources
import androidx.annotation.PluralsRes
import androidx.annotation.StringRes

/** Text chosen by a ViewModel and resolved where it is displayed, in the current language. */
sealed interface UiText {
    fun resolve(resources: Resources): String

    /** Text that is not ours to translate, such as what Git reported. */
    data class Raw(val value: String) : UiText {
        override fun resolve(resources: Resources) = value
    }

    data class Res(@StringRes val id: Int, val args: List<Any> = emptyList()) : UiText {
        constructor(@StringRes id: Int, vararg args: Any) : this(id, args.toList())

        override fun resolve(resources: Resources): String =
            resources.getString(id, *resolved(resources, args))
    }

    data class Plural(@PluralsRes val id: Int, val count: Int) : UiText {
        override fun resolve(resources: Resources): String = resources.getQuantityString(id, count, count)
    }
}

private fun resolved(resources: Resources, args: List<Any>): Array<Any> =
    args.map { if (it is UiText) it.resolve(resources) else it }.toTypedArray()
