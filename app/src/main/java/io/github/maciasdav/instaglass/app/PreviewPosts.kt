package io.github.maciasdav.instaglass.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import io.github.maciasdav.instaglass.R

/**
 * The photos of the preview posts. They belong to @mha.mahamek and are used
 * with their permission, on the condition that their name is shown: it's on
 * every post, in the follow invite after a like and in About. They are not
 * covered by the project's MIT license (see NOTICE).
 */
internal object PreviewPosts {

    /** The photos' author. */
    const val CREATOR = "mha.mahamek"

    private val photos = listOf(
        R.drawable.preview_post_0,
        R.drawable.preview_post_1,
        R.drawable.preview_post_2,
        R.drawable.preview_post_3,
    )

    @Volatile
    var images: List<Bitmap> = emptyList()
        private set

    /** [CREATOR]'s profile picture. */
    @Volatile
    var avatar: Bitmap? = null
        private set

    fun load(context: Context) {
        val res = context.resources
        avatar = BitmapFactory.decodeResource(res, R.drawable.preview_avatar)
        images = photos.mapNotNull { BitmapFactory.decodeResource(res, it) }
    }
}
