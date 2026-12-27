package dev.migpbor.breu.data.books

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.annotation.Resetter
import org.robolectric.shadow.api.Shadow
import org.robolectric.shadows.ShadowNativeBitmapFactory
import org.robolectric.util.ReflectionHelpers.ClassParameter

/** Counts the images that are decoded from bytes, as every cover is, and still decodes them. */
@Implements(value = BitmapFactory::class, callNativeMethodsByDefault = true)
class CoverDecodes : ShadowNativeBitmapFactory() {
    companion object {
        var count = 0

        @Implementation
        @JvmStatic
        fun decodeByteArray(data: ByteArray, offset: Int, length: Int, options: BitmapFactory.Options?): Bitmap? {
            count++
            return Shadow.directlyOn(
                BitmapFactory::class.java,
                "decodeByteArray",
                ClassParameter.from(ByteArray::class.java, data),
                ClassParameter.from(Int::class.java, offset),
                ClassParameter.from(Int::class.java, length),
                ClassParameter.from(BitmapFactory.Options::class.java, options)
            )
        }

        @Resetter
        @JvmStatic
        fun reset() {
            count = 0
        }
    }
}
