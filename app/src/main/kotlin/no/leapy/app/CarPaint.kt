package no.leapy.app

import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF

/**
 * Paint colours of the Leapmotor C10. Each carries a tone curve measured from Leapmotor's own
 * configurator pictures: index = brightness rank of a paint pixel (0 darkest, 255 brightest),
 * value = the RGB that rank has on a car of this colour.
 */
enum class PaintColor(val label: String, val swatch: Long, private val curveHex: String) {
    LIGHT_WHITE("Light White", 0xFFE9E9E6, "3e3e3d5959586767656f6f6d7878767c7c7a7d7d7b7f7f7d80807e80807e81817f8282808383818484828585838787858888868989878a8a888c8c8a8d8d8b8e8e8c8f8f8d91918f9292909393919494929595939595939696949797959797959898969999979a9a989c9c9a9d9d9b9e9e9ca0a09ea1a19fa3a3a1a4a4a2a5a5a3a6a6a4a6a6a4a7a7a4a8a8a5a8a9a5a9a9a6a9aaa6aaaaa7aaaba7ababa8acada9acada9adaeaaadaeaaaeafabafb0acafb0acb0b1adb0b1adb1b2adb1b2aeb2b3aeb3b4afb3b4afb4b5b0b4b5b1b5b6b1b5b6b2b6b7b3b6b7b3b7b8b4b8b8b4b8b8b5b8b9b5b9b9b6b9bab6babab7babab7bbbbb8bbbbb8bbbcb8bcbcb9bcbcb9bcbdb9bcbdb9bcbdb9bdbdbabdbdbabdbebabdbebabebebbbebebbbebfbbbebfbbbebfbbbfbfbcbfbfbcbfc0bcbfc0bcbfc0bcbfc0bcc0c0bdc0c0bdc0c1bdc0c1bdc0c1bdc0c1bec1c1bec1c2bec1c2bec1c2bec2c2bfc2c2bfc2c3bfc2c3bfc2c3c0c3c3c0c3c3c0c3c4c0c3c4c0c4c4c1c4c4c1c4c5c1c4c5c1c5c5c2c5c5c2c5c6c2c5c6c2c6c6c3c6c6c3c6c7c3c6c7c3c7c7c4c7c7c4c7c8c4c7c8c4c8c8c5c8c8c5c8c9c5c8c9c5c9c9c6c9cac6c9cac6c9cac7cacac7cacbc7cacbc7cbcbc8cbcbc8cbccc8cbccc8ccccc9ccccc9cccdc9cccdc9cdcdcacdcdcacdcdcacececbcececccececccecfcccfcfcccfcfcdd0d0cdd0d0ced0d0ced1d1ced1d1cfd1d1cfd2d2d0d2d2d0d3d3d0d3d3d1d3d3d1d4d4d2d4d4d2d4d4d2d5d5d3d5d5d3d5d5d3d6d6d4d6d6d4d6d6d4d6d6d4d7d7d5d7d7d5d7d7d5d8d8d6d8d8d6d9d9d7d9d9d7d9d9d7dadad8dadad8dadad8dbdbd9dbdbd9dbdbd9dcdcdadcdcdadcdcdadcdcdadddddbdddddbdededcdededcdededcdededcdfdfdddfdfdddfdfdde0e0dee0e0dee0e0dee0e0dee1e1dfe1e1dfe2e2e0e2e2e0e2e2e0e3e3e1e3e3e1e4e4e2e4e4e2e4e4e2e5e5e3e5e5e3e5e5e3e5e5e3e6e6e4e6e6e4e6e6e4e6e6e4e6e6e4e7e7e5e7e7e5e7e7e5e7e7e5e7e7e5e8e8e6e8e8e6e8e8e6e9e9e7e9e9e7eaeae8ebebe9ececeaececeaededebeeeeecefefedf7f7f5"),
    TUNDRA_GREY("Tundra Grey", 0xFFC9C7C7, "2422234b494b5553555d5b5c6462646967696e6c6e716f7172707373717474727575737676747776747777757878767878767979777a7a787a7b787b7b797b7c7a7c7c7a7c7d7b7d7e7c7e7e7c7e7f7d7f807e80817f808280818280818381828482838583848684858785868886878987888a88898b888a8c898a8c898a8d8a8b8d8a8b8e8b8c8e8b8c8e8b8c8e8c8d8e8c8d8e8c8d8f8d8e8f8d8e908e8f908e8f908e8f918f90918f90928f919290919290919391929391929391929492939492939492939592949592949592949693949693949693949794959794959794959795969795969795969795969896979896979896979997989997989997989997989997989997989a98999a98999a98999a98999a98999b999a9b999a9b999a9b999a9c9a9b9c9a9b9c9a9b9c9a9b9d9b9c9d9b9c9d9b9c9e9b9c9e9b9c9e9b9c9e9c9d9e9c9d9f9d9ea09e9fa19fa0a2a0a1a3a1a2a4a2a3a5a3a4a6a4a5a9a7a8abaaaaaeacacb0aeaeb2b0b1b4b2b2b5b4b4b7b5b5b8b6b7b9b7b8bab8b8bbb9b9bcbababcbababdbbbbbebcbcbebdbcbfbdbdc0bebec0bebec0bebec0bfbec0bfbec1bfbfc1c0bfc1c0bfc1c0bfc2c0c0c2c0c0c2c1c0c3c1c1c3c1c1c3c1c1c3c2c1c4c2c2c4c2c2c4c2c2c4c2c2c4c2c2c5c3c2c5c3c2c5c3c3c5c3c3c5c4c3c5c4c3c5c4c3c6c4c3c6c4c3c6c5c4c6c5c4c6c5c4c6c5c4c7c5c5c7c5c5c7c6c5c7c6c5c8c6c6c8c6c6c8c7c6c8c7c6c9c7c6c9c7c6c9c7c7c9c8c7c9c8c7cac8c8cac8c8cac9c8cac9c8cac9c8cac9c8cbc9c9cbc9c9cbcac9cccac9cccacacccacacccbcacdcbcbcdcbcbcdcbcbcdcbcbcdcccbcdcccbcdcccbcecccccecccccecdcccecdcccfcdcccfcdcccfcdcdcfcecdcfcecdcfcecdcfcecdd0ceced0ceced0cfced0cfced1cfcfd1cfcfd1cfcfd1cfcfd1d0cfd1d0cfd2d0d0d2d0d0d2d1d0d2d1d0d3d1d0d3d2d1d3d2d1d3d2d1d4d2d2d4d2d2d4d3d2d5d3d3d5d3d3d5d4d3d6d4d4d6d5d4d7d6d5d7d6d5d8d6d6d8d7d6d9d7d7d9d8d7dad8d8dad9d8dcdadadddbdadedddcdfdedde1e0dfe4e2e2e7e6e6ecebebf7f6f7"),
    CANOPY_GREY("Canopy Grey", 0xFF55575C, "0202020707080b0b0c0e0e0f11111211111211111212121312121312121312121313131413131413131413131414141514141514141515151615151615151615151616161716161816161816161816171817171917171917181918181a18181a18181a19191b19191b1a1a1c1a1a1c1a1b1d1b1b1d1b1b1d1b1c1e1c1c1e1c1c1e1c1d1f1d1d1f1d1d1f1d1e201e1e211e1f211e1f221f1f221f202320202321212421222521222522222622232723242723242824252925252925262a26262a26272b27272b27282c27282c28292c28292d29292d292a2e292a2e2a2b2f2a2b2f2b2c302c2c302c2d312d2d312d2e322e2e322e2f332f2f332f30342f303430303430313531313531323531323632323632333632333733333733343733343834343834353834353935353935363935363a36363a36373a36373b37373b37383b37383c38383c38383c38393c38393d39393d393a3e393a3e3a3a3e3a3b3f3b3b3f3b3b3f3b3c403c3c403c3c403c3d413d3d413d3d413d3d423e3e423e3e433e3f433e3f433f3f443f40443f404440404540414540414541424641424642424742434843434843444944444944454a45454a45464b46464b46474c47474c47484d48484d48494e48494e494a4f494a4f4a4b504a4b504b4c514c4d524c4d524d4e534e4f544e4f544f505550515651525752535853545954555a55565b56575c57585d595a5f595a605b5c615c5d625d5e635d5e635e5f645f606560616661626763646964656a65666b66676c68696e696a6f6a6b706c6d726e6f746f707571727772737873747975767b77787d78797e7a7b807c7d827d7e837f808580818682838884858a86878c87888d898a8f8a8b908c8d928e8f948f909591929792939894959a95969b96979d98999e999a9f9a9ba09b9ca19c9da29d9ea39d9fa49ea0a59fa0a5a0a1a6a1a2a7a1a2a7a2a3a8a3a4a9a4a5aaa4a5aaa5a6aba6a7aca7a8aca7a8ada8a9aea9aaafaaabafaaabb0abacb0adaeb2afafb3b0b1b5b2b3b6b4b4b8b5b6b9b6b7bbb7b8bcb9babdbcbcc0bfbfc3c5c6c9cdced0e5e5e8"),
    METALLIC_BLACK("Metallic Black", 0xFF141414, "0000000101010101010101010101010101010101010101010101010101010101010101010101010202020202020202020202020202020303030303030303030404040404040404040505050505050505050505050505050606060606060606060606060606060606060606060606060606060606060707070707070707070707070707070707070707070707070707070707070808080808080808080808080808080808080808080808080909090909090909090909090909090909090909090909090909090909090909090a0a0a0a0a0a0a0a0a0a0a0a0a0a0a0a0a0a0a0a0a0a0a0a0a0a0a0a0a0a0a0a0a0b0b0b0b0b0b0b0b0b0b0b0b0b0b0b0b0b0b0b0b0b0b0b0b0b0b0b0b0b0b0b0b0b0c0c0c0c0c0c0c0c0c0c0c0c0c0c0c0c0c0c0c0c0c0c0c0c0c0c0c0d0d0d0d0d0d0d0d0d0d0d0d0d0d0d0d0d0d0e0e0e0e0e0e0e0e0e0e0e0e0f0f0f0f0f0f1010101010101111111111111212121313131313131414141515151515151616161717171717171818181919191919191a1a1a1a1a1a1b1b1b1c1c1c1c1c1c1d1d1d1d1d1d1e1e1e1f1f1f1f1f1f2020202121212222222222222323232424242525252626262727272727272828282929292a2a2a2b2b2b2c2c2c2d2d2d2d2d2d2e2e2e2f2f2f3030303131313232323333333434343535353636363737373838383939393a3a3a3b3b3b3c3c3c3d3d3d3e3e3e3f3f3f4040404141414242424343434444444444444545454646464747474848484949494a4a4a4b4b4b4b4b4b4c4c4c4d4d4d4e4e4e4f4f4f5050505050505151515252525353535454545555555555555656565757575858585858585959595959595a5a5a5b5b5b5c5c5c5c5c5c5d5d5d5e5e5e5f5f5f6060606161616262626262636363636464646565656666666667676768686868686969696a6a6a6b6b6b6b6c6c6c6c6c6d6d6d6e6e6e6e6f6f6f70707070707171717272727373737474747575757676767777777878787979797c7c7c7e7e7e8181818484848888888d8d8d9191919393939595959696969797979999999e9e9ea5a5a5b8b8b8"),
    GLAZED_GREEN("Glazed Green", 0xFF1E3A2C, "000000000401010702010903010a03010a04010b04010c04010c05010d05010d05010d05010d05010e06010e06010f06010f06010f06010f0601100701100701100701100701110702110702110702120802120802120802120802120802130802130802140902140902140902140902140902140902150902150902150a02150a02160a02160a02160a02160a02160a02160b02160b02170b02170b02180b02180b02180b02180b02180b02180c02180c02190c02190c02190c03190c03190c031a0d031a0d031a0d031a0d031a0d031a0d031a0d031b0d031b0d031b0e031b0e031b0e031b0e031c0e031c0e031c0e031c0e031c0e041d0f041d0f041d0f041d0f041d0f041d0f041e0f041e0f041e10041e10041e10041f10041f10041f11041f110420110420110520110521120521120521120521120521120522130522130622130623140623140723140723150724150824150924160924160a24170a25170b25180b25180c25180c25180c25190c25190d25190d25190d25190e251a0e251a0e251a0f251b10251b10251b11251c11251c11251c12261d12261d13271e13271e13271e14281f14291f142920152a21152a21152a21162b22162b23172c23172c24172d24182d25182e25192e26192f261a2f271b30281b30281c31291d31291d322a1f332b1f332b20342c21342d22342d22352e23362f24362f243730253831253831263932263932273a33283b34283b34293c352a3d362a3d362b3e372c3f382c3f382d40392d41392e413a2e423b2f433b30433c30443d31453d31463e32463e32473f334840334840344941344a41354a42354b43364c43364c44374d44374d44384e45384f45394f463a50473a50473b51483c51493d52493e534a3f534b40544c41554c42554d42564e43574f445850455951455a52465b52475c53485c54485d55495e55495e564a5f574b60574c61584c61594d62594d625a4e635a4e635b4f645b50645c50655c51665d52665e55665f5867615b68635e6864606a66616b67626c68626c68646e6a68726e6c7773727d797a8480ced8d7");

    val curve: IntArray by lazy {
        IntArray(256) { i -> 0xFF000000.toInt() or curveHex.substring(i * 6, i * 6 + 6).toInt(16) }
    }

    companion object {
        fun of(name: String?): PaintColor? = entries.firstOrNull { it.name == name }
    }
}

/**
 * Repaints the body of Leapmotor's car picture in another [PaintColor].
 *
 * Which pixels are paint is decided by shape: everything opaque in the car picture except windows,
 * roof rails, mirror, light bar, the plate, black lower grille, sills, wheels and the ground shadow. Those
 * areas are given as fractions of the car's bounding box in the C10 picture, so they fit any size.
 * Each paint pixel keeps its brightness rank and takes that rank's colour from the chosen curve,
 * which keeps reflections and shading where they were.
 */
class CarPaint private constructor(
    private val width: Int,
    private val height: Int,
    /** Paint coverage per pixel, 0-255. */
    private val mask: ByteArray,
    /** Brightness (0-255) to brightness rank (0-255) among the paint pixels. */
    private val rank: IntArray,
) {
    fun apply(src: Bitmap, color: PaintColor): Bitmap {
        if (src.width != width || src.height != height) return src
        val px = IntArray(width * height)
        src.getPixels(px, 0, width, 0, 0, width, height)
        val curve = color.curve
        for (i in px.indices) {
            val m = mask[i].toInt() and 0xFF
            if (m == 0) continue
            val p = px[i]
            val r = (p shr 16) and 0xFF; val g = (p shr 8) and 0xFF; val b = p and 0xFF
            val t = curve[rank[(r + g + b) / 3]]
            val nr = r + (((t shr 16) and 0xFF) - r) * m / 255
            val ng = g + (((t shr 8) and 0xFF) - g) * m / 255
            val nb = b + ((t and 0xFF) - b) * m / 255
            px[i] = (p and 0xFF000000.toInt()) or (nr shl 16) or (ng shl 8) or nb
        }
        return Bitmap.createBitmap(px, width, height, Bitmap.Config.ARGB_8888)
    }

    companion object {
        /** Background the car is measured against, the same as the app's. */
        private const val BG_R = 0x0B; private const val BG_G = 0x0D; private const val BG_B = 0x11

        private val AREAS = listOf(
        floatArrayOf(0.1993f, 0.2907f, 0.3478f, 0.055f, 0.6663f, 0.0374f, 0.8391f, 0.0478f, 0.9228f, 0.1925f, 0.9363f, 0.2442f, 0.8661f, 0.268f, 0.7527f, 0.2887f, 0.6447f, 0.3031f, 0.6123f, 0.3011f, 0.5745f, 0.3031f),
        floatArrayOf(0.3856f, 0.0426f, 0.418f, 0.0033f, 0.6555f, 0.0012f, 0.8553f, 0.0426f, 0.8607f, 0.0633f, 0.3478f, 0.0736f),
        floatArrayOf(0.6069f, 0.2804f, 0.6501f, 0.239f, 0.7149f, 0.2494f, 0.7257f, 0.3011f, 0.6717f, 0.3217f, 0.6447f, 0.3631f, 0.6123f, 0.3527f),
        floatArrayOf(0.0211f, 0.4355f, 0.2938f, 0.4561f, 0.4881f, 0.4355f, 0.4962f, 0.4561f, 0.4557f, 0.5182f, 0.391f, 0.5233f, 0.2938f, 0.4923f, 0.0238f, 0.5078f),
        floatArrayOf(0.1064f, 0.6112f, 0.2366f, 0.6112f, 0.2366f, 0.7022f, 0.1064f, 0.7022f),
        floatArrayOf(-0.0064f, 0.696f, 0.0649f, 0.6898f, 0.249f, 0.696f, 0.2841f, 0.6898f, 0.4331f, 0.6991f, 0.4363f, 0.8149f, 0.4935f, 0.8356f, 0.5097f, 0.8511f, -0.0064f, 0.8511f),
        floatArrayOf(0.6204f, 0.8128f, 0.8877f, 0.7301f, 0.8904f, 0.7611f, 0.6231f, 0.849f),
        floatArrayOf(-0.0302f, 0.849f, 0.5097f, 0.8593f, 0.6717f, 0.8387f, 0.8877f, 0.7559f, 1.0226f, 0.7043f, 1.0496f, 0.7043f, 1.0496f, 1.0764f, -0.0302f, 1.0764f),
        )
        private val WHEELS = listOf(
        floatArrayOf(0.4854f, 0.5027f, 0.6366f, 0.9679f),
        floatArrayOf(0.8742f, 0.4716f, 0.9983f, 0.8542f),
        floatArrayOf(0.0454f, 0.7663f, 0.2182f, 0.9317f),
        )
        private const val FEATHER = 0.00349f

        /** Builds the paint mask for [car], the closed car with nothing open. */
        fun measure(car: Bitmap): CarPaint? {
            val w = car.width; val h = car.height
            val px = IntArray(w * h)
            car.getPixels(px, 0, w, 0, 0, w, h)
            // Bounding box of what stands out from the app background (the car and its darkest shadow).
            var x0 = w; var y0 = h; var x1 = -1; var y1 = -1
            for (y in 0 until h) for (x in 0 until w) {
                val p = px[y * w + x]
                val a = (p ushr 24) and 0xFF
                if (a == 0) continue
                val r = BG_R + (((p shr 16) and 0xFF) - BG_R) * a / 255
                val g = BG_G + (((p shr 8) and 0xFF) - BG_G) * a / 255
                val b = BG_B + ((p and 0xFF) - BG_B) * a / 255
                if (Math.abs(r - BG_R) + Math.abs(g - BG_G) + Math.abs(b - BG_B) > 15) {
                    if (x < x0) x0 = x; if (x > x1) x1 = x; if (y < y0) y0 = y; if (y > y1) y1 = y
                }
            }
            if (x1 <= x0 || y1 <= y0) return null
            val bw = (x1 - x0).toFloat(); val bh = (y1 - y0).toFloat()

            // Draw the areas that are not paint, softened at the edges.
            val excl = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val c = Canvas(excl)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xFFFFFFFF.toInt()
                val r = FEATHER * bw
                if (r >= 0.5f) maskFilter = BlurMaskFilter(r * 1.5f, BlurMaskFilter.Blur.NORMAL)
            }
            for (a in AREAS) {
                val path = Path()
                var i = 0
                while (i < a.size) {
                    val x = x0 + a[i] * bw; val y = y0 + a[i + 1] * bh
                    if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                    i += 2
                }
                path.close()
                c.drawPath(path, paint)
            }
            for (e in WHEELS) c.drawOval(RectF(x0 + e[0] * bw, y0 + e[1] * bh, x0 + e[2] * bw, y0 + e[3] * bh), paint)
            val ex = IntArray(w * h)
            excl.getPixels(ex, 0, w, 0, 0, w, h)
            excl.recycle()

            val mask = ByteArray(w * h)
            val hist = IntArray(256)
            for (i in px.indices) {
                val a = (px[i] ushr 24) and 0xFF
                val e = (ex[i] ushr 24) and 0xFF
                val m = a * (255 - e) / 255
                mask[i] = m.toByte()
                if (m > 127) {
                    val p = px[i]
                    hist[(((p shr 16) and 0xFF) + ((p shr 8) and 0xFF) + (p and 0xFF)) / 3]++
                }
            }
            val total = hist.sum()
            if (total == 0) return null
            val rank = IntArray(256)
            var acc = 0
            for (l in 0..255) { acc += hist[l]; rank[l] = (acc.toLong() * 255 / total).toInt() }
            return CarPaint(w, h, mask, rank)
        }
    }
}
