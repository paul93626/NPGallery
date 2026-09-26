package com.np.gallery.model

data class ImageModel(
    val id: String = java.util.UUID.randomUUID().toString(),
    val path: String = "",
    val thumbnailPath: String = "",
    val dateTaken: Long = System.currentTimeMillis(),
    val width: Int = 0,
    val height: Int = 0,
    var isSelected: Boolean = false
)