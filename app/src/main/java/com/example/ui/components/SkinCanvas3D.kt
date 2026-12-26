package com.example.ui.components

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.layout.ContentScale
import coil.compose.AsyncImage
import com.example.ui.theme.BorderHairline
import com.example.ui.theme.RoyalViolet
import java.io.File
import kotlin.math.cos
import kotlin.math.sin

private data class Vec3(val x: Float, val y: Float, val z: Float)

private data class CachedFace(
    val corners: List<Vec3>,
    val pixels: IntArray, // Pre-sampled ARGB pixel array — zero JNI calls during drag!
    val uw: Int,
    val vh: Int,
    val shade: Float,
    val isOverlay: Boolean,
)

private class CachedSkinData(
    val width: Int,
    val height: Int,
    val pixels: IntArray,
    val imageBitmap: ImageBitmap,
) {
    fun sampleFace(u: Int, v: Int, uw: Int, vh: Int): IntArray {
        val out = IntArray(uw * vh)
        for (py in 0 until vh) {
            val sy = (v + py).coerceIn(0, height - 1)
            val rowOff = sy * width
            val outOff = py * uw
            for (px in 0 until uw) {
                val sx = (u + px).coerceIn(0, width - 1)
                out[outOff + px] = pixels[rowOff + sx]
            }
        }
        return out
    }
}

@Composable
private fun rememberCachedSkin(filePath: String?): CachedSkinData? {
    return remember(filePath) {
        if (filePath.isNullOrBlank()) return@remember null
        val file = File(filePath)
        if (!file.exists()) return@remember null
        runCatching {
            val bmp: Bitmap = BitmapFactory.decodeFile(file.absolutePath) ?: return@runCatching null
            val px = IntArray(bmp.width * bmp.height)
            bmp.getPixels(px, 0, bmp.width, 0, 0, bmp.width, bmp.height)
            CachedSkinData(bmp.width, bmp.height, px, bmp.asImageBitmap())
        }.getOrNull()
    }
}

@Composable
fun SkinHeadAvatar(
    skinFilePath: String?,
    modifier: Modifier = Modifier,
    fallbackUrl: String? = null,
) {
    val skin = rememberCachedSkin(skinFilePath)

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(Color(0xFF231F3A))
            .border(1.dp, BorderHairline, RoundedCornerShape(8.dp))
    ) {
        if (skin != null && skin.width >= 64 && skin.height >= 32) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width.toInt()
                val h = size.height.toInt()
                drawImage(
                    image = skin.imageBitmap,
                    srcOffset = IntOffset(8, 8),
                    srcSize = IntSize(8, 8),
                    dstOffset = IntOffset.Zero,
                    dstSize = IntSize(w, h),
                    filterQuality = FilterQuality.None,
                )
                drawImage(
                    image = skin.imageBitmap,
                    srcOffset = IntOffset(40, 8),
                    srcSize = IntSize(8, 8),
                    dstOffset = IntOffset.Zero,
                    dstSize = IntSize(w, h),
                    filterQuality = FilterQuality.None,
                )
            }
        } else if (!fallbackUrl.isNullOrBlank()) {
            AsyncImage(
                model = fallbackUrl,
                contentDescription = "Player skin head",
                contentScale = ContentScale.Crop,
                filterQuality = FilterQuality.None,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawRect(color = RoyalViolet.copy(alpha = 0.45f))
            }
        }
    }
}

/**
 * Silky-smooth 60fps 3D-projected Minecraft skin viewer using a pre-sampled IntArray pixel cache,
 * subtle idle breathing sway, and reusable Path drawing to avoid per-frame allocations.
 */
@Composable
fun SkinCanvas3D(
    skinFilePath: String?,
    isSlim: Boolean,
    showOverlay: Boolean,
    yawDeg: Float,
    pitchDeg: Float,
    idleAnimate: Boolean = true,
    onRotate: (deltaYaw: Float, deltaPitch: Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val skin = rememberCachedSkin(skinFilePath)
    val reusablePath = remember { Path() }

    val breathPhase = if (idleAnimate) {
        val infiniteTransition = rememberInfiniteTransition(label = "skin_idle")
        infiniteTransition.animateFloat(
            initialValue = 0f,
            targetValue = (Math.PI * 2).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 3600, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "skin_breath",
        ).value
    } else 0f

    // Precompute face geometry + sampled IntArray pixels whenever skin/model/overlay changes
    val prebuiltFaces = remember(skin, isSlim, showOverlay) {
        if (skin == null || skin.width < 64 || skin.height < 32) return@remember emptyList()
        val armW = if (isSlim) 3f else 4f
        val armUw = if (isSlim) 3 else 4
        val list = mutableListOf<CachedFace>()

        fun addBox(
            cxBox: Float, cyBox: Float, czBox: Float,
            bw: Float, bh: Float, bd: Float,
            uOrigin: Int, vOrigin: Int,
            texW: Int, texH: Int, texD: Int,
            inflate: Float = 0f,
            isOverlay: Boolean = false,
        ) {
            val hx = bw / 2f + inflate
            val hy = bh / 2f + inflate
            val hz = bd / 2f + inflate

            val p000 = Vec3(cxBox - hx, cyBox - hy, czBox + hz)
            val p100 = Vec3(cxBox + hx, cyBox - hy, czBox + hz)
            val p110 = Vec3(cxBox + hx, cyBox + hy, czBox + hz)
            val p010 = Vec3(cxBox - hx, cyBox + hy, czBox + hz)

            val p001 = Vec3(cxBox - hx, cyBox - hy, czBox - hz)
            val p101 = Vec3(cxBox + hx, cyBox - hy, czBox - hz)
            val p111 = Vec3(cxBox + hx, cyBox + hy, czBox - hz)
            val p011 = Vec3(cxBox - hx, cyBox + hy, czBox - hz)

            fun push(corners: List<Vec3>, u: Int, v: Int, uw: Int, vh: Int, shade: Float) {
                val px = skin.sampleFace(u, v, uw, vh)
                // Skip completely transparent overlay faces immediately!
                if (isOverlay && px.all { (it ushr 24) < 20 }) return
                list += CachedFace(corners, px, uw, vh, shade, isOverlay)
            }

            push(listOf(p000, p100, p110, p010), uOrigin + texD, vOrigin + texD, texW, texH, 1.0f)
            push(listOf(p101, p001, p011, p111), uOrigin + texD + texW + texD, vOrigin + texD, texW, texH, 0.87f)
            push(listOf(p001, p000, p010, p011), uOrigin, vOrigin + texD, texD, texH, 0.85f)
            push(listOf(p100, p101, p111, p110), uOrigin + texD + texW, vOrigin + texD, texD, texH, 0.90f)
            push(listOf(p001, p101, p100, p000), uOrigin + texD, vOrigin, texW, texD, 1.06f)
            push(listOf(p010, p110, p111, p011), uOrigin + texD + texW, vOrigin, texW, texD, 0.72f)
        }

        addBox(0f, -12f, 0f, 8f, 8f, 8f, 0, 0, 8, 8, 8)
        addBox(0f, -2f, 0f, 8f, 12f, 4f, 16, 16, 8, 12, 4)
        addBox(-(4f + armW / 2f), -2f, 0f, armW, 12f, 4f, 40, 16, armUw, 12, 4)
        addBox(4f + armW / 2f, -2f, 0f, armW, 12f, 4f, 32, 48, armUw, 12, 4)
        addBox(-2f, 10f, 0f, 4f, 12f, 4f, 0, 16, 4, 12, 4)
        addBox(2f, 10f, 0f, 4f, 12f, 4f, 16, 48, 4, 12, 4)

        if (showOverlay && skin.height >= 64) {
            addBox(0f, -12f, 0f, 8f, 8f, 8f, 32, 0, 8, 8, 8, inflate = 0.44f, isOverlay = true)
            addBox(0f, -2f, 0f, 8f, 12f, 4f, 16, 32, 8, 12, 4, inflate = 0.26f, isOverlay = true)
            addBox(-(4f + armW / 2f), -2f, 0f, armW, 12f, 4f, 40, 32, armUw, 12, 4, inflate = 0.26f, isOverlay = true)
            addBox(4f + armW / 2f, -2f, 0f, armW, 12f, 4f, 48, 48, armUw, 12, 4, inflate = 0.26f, isOverlay = true)
        }
        list
    }

    Canvas(
        modifier = modifier
            .background(
                Brush.radialGradient(
                    colors = listOf(
                        RoyalViolet.copy(alpha = 0.20f),
                        Color(0xFF141222),
                        Color(0xFF0E0D16),
                    )
                )
            )
            .pointerInput(Unit) {
                detectDragGestures { change, dragAmount ->
                    change.consume()
                    onRotate(dragAmount.x * 0.55f, dragAmount.y * 0.30f)
                }
            }
    ) {
        val cx = size.width / 2f
        val bobY = if (idleAnimate) sin(breathPhase) * 3.5f else 0f
        val cy = size.height * 0.52f + bobY
        val scale = (minOf(size.width, size.height) / 42f).coerceAtLeast(3f)

        // Subtle glowing crystal pedestal
        drawOval(
            brush = Brush.radialGradient(
                colors = listOf(RoyalViolet.copy(alpha = 0.28f), Color.Transparent),
                center = Offset(cx, size.height * 0.52f + 16f * scale),
                radius = 12f * scale,
            ),
            topLeft = Offset(cx - 11f * scale, size.height * 0.52f + 13.5f * scale),
            size = Size(22f * scale, 5f * scale),
        )

        if (prebuiltFaces.isEmpty()) return@Canvas

        val swayYaw = if (idleAnimate) sin(breathPhase * 0.5f) * 3.5f else 0f
        val yawRad = Math.toRadians((yawDeg + swayYaw).toDouble())
        val pitchRad = Math.toRadians(pitchDeg.toDouble())
        val cosY = cos(yawRad).toFloat()
        val sinY = sin(yawRad).toFloat()
        val cosP = cos(pitchRad).toFloat()
        val sinP = sin(pitchRad).toFloat()

        fun rotate(p: Vec3): Vec3 {
            val rx = p.x * cosY + p.z * sinY
            val rz = -p.x * sinY + p.z * cosY
            val ry = p.y * cosP - rz * sinP
            val finalZ = p.y * sinP + rz * cosP
            return Vec3(rx, ry, finalZ)
        }

        val visible = ArrayList<Pair<Float, CachedFace>>(prebuiltFaces.size)
        for (face in prebuiltFaces) {
            val r0 = rotate(face.corners[0])
            val r1 = rotate(face.corners[1])
            val r2 = rotate(face.corners[2])
            val r3 = rotate(face.corners[3])
            val e1x = r1.x - r0.x
            val e1y = r1.y - r0.y
            val e2x = r2.x - r0.x
            val e2y = r2.y - r0.y
            if (e1x * e2y - e1y * e2x >= -0.05f) {
                val avgZ = (r0.z + r1.z + r2.z + r3.z) * 0.25f + if (face.isOverlay) 0.08f else 0f
                visible += avgZ to face.copy(corners = listOf(r0, r1, r2, r3))
            }
        }
        visible.sortBy { it.first }

        for ((_, face) in visible) {
            drawCachedQuad(reusablePath, face, cx, cy, scale)
        }
    }
}

private fun DrawScope.drawCachedQuad(
    path: Path,
    face: CachedFace,
    cx: Float,
    cy: Float,
    scale: Float,
) {
    val c0 = face.corners[0]
    val c1 = face.corners[1]
    val c2 = face.corners[2]
    val c3 = face.corners[3]

    val uw = face.uw
    val vh = face.vh
    val invW = 1f / uw
    val invH = 1f / vh
    val shade = face.shade

    // Inline bilinear projection with zero heap allocations per pixel for smooth 60-120fps drag
    val d01x = c1.x - c0.x
    val d01y = c1.y - c0.y
    val d01z = c1.z - c0.z
    val d32x = c2.x - c3.x
    val d32y = c2.y - c3.y
    val d32z = c2.z - c3.z

    for (py in 0 until vh) {
        val v0 = py * invH
        val v1 = (py + 1) * invH
        val rowOff = py * uw
        for (px in 0 until uw) {
            val argb = face.pixels[rowOff + px]
            val alpha = (argb ushr 24) and 0xFF
            if (alpha < 20) continue

            val u0 = px * invW
            val u1 = (px + 1) * invW

            val t0x = c0.x + d01x * u0; val t0y = c0.y + d01y * u0; val t0z = c0.z + d01z * u0
            val b0x = c3.x + d32x * u0; val b0y = c3.y + d32y * u0; val b0z = c3.z + d32z * u0
            val t1x = c0.x + d01x * u1; val t1y = c0.y + d01y * u1; val t1z = c0.z + d01z * u1
            val b1x = c3.x + d32x * u1; val b1y = c3.y + d32y * u1; val b1z = c3.z + d32z * u1

            val tlx = t0x + (b0x - t0x) * v0; val tly = t0y + (b0y - t0y) * v0; val tlz = t0z + (b0z - t0z) * v0
            val trx = t1x + (b1x - t1x) * v0; val try_ = t1y + (b1y - t1y) * v0; val trz = t1z + (b1z - t1z) * v0
            val brx = t1x + (b1x - t1x) * v1; val bry = t1y + (b1y - t1y) * v1; val brz = t1z + (b1z - t1z) * v1
            val blx = t0x + (b0x - t0x) * v1; val bly = t0y + (b0y - t0y) * v1; val blz = t0z + (b0z - t0z) * v1

            val s0 = scale / (1f - tlz * 0.011f)
            val s1 = scale / (1f - trz * 0.011f)
            val s2 = scale / (1f - brz * 0.011f)
            val s3 = scale / (1f - blz * 0.011f)

            val r = (((argb shr 16) and 0xFF) * shade).toInt().coerceIn(0, 255)
            val g = (((argb shr 8) and 0xFF) * shade).toInt().coerceIn(0, 255)
            val b = ((argb and 0xFF) * shade).toInt().coerceIn(0, 255)

            path.reset()
            path.moveTo(cx + tlx * s0, cy + tly * s0)
            path.lineTo(cx + trx * s1, cy + try_ * s1)
            path.lineTo(cx + brx * s2, cy + bry * s2)
            path.lineTo(cx + blx * s3, cy + bly * s3)
            path.close()
            drawPath(path = path, color = Color(r, g, b, alpha))
        }
    }
}
