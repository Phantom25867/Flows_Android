package com.gokhan.goflows.data.local

import android.content.Context

object CategoryNameResolver {
    fun resolve(context: Context, nameKey: String): String {
        val resourceId = context.resources.getIdentifier(nameKey, "string", context.packageName)
        return if (resourceId == 0) nameKey else context.getString(resourceId)
    }
}
