package de.teutonstudio.zentralbank.spielbrett

import com.google.android.filament.Box
import com.google.android.filament.Engine
import com.google.android.filament.IndexBuffer
import com.google.android.filament.MaterialInstance
import com.google.android.filament.RenderableManager
import com.google.android.filament.VertexBuffer
import io.github.sceneview.math.Direction
import io.github.sceneview.math.normalToTangent
import io.github.sceneview.node.RenderableNode
import io.github.sceneview.safeDestroyIndexBuffer
import io.github.sceneview.safeDestroyVertexBuffer
import java.nio.FloatBuffer
import java.nio.ShortBuffer

/** Vegetation ist statisch. Nach dem Packen brauchen wir weder die Mesh-Objekte
 * noch eine zweite Liste von SceneView-Vertices für die gesamte Karte. */
internal class VegetationsPuffer(mesh: GelaendeMeshDaten) {
    private val punkte = FloatBuffer.allocate(mesh.ecken.size * 7)
    private val indizes = ShortBuffer.allocate(mesh.indizes.size)
    private val grenzen: Box

    init {
        require(mesh.ecken.size <= 65536) { "Vegetationsgruppe zu groß für 16-Bit-Indizes" }
        val start = mesh.ecken.first().position
        var minX = start.x
        var minY = start.y
        var minZ = start.z
        var maxX = start.x
        var maxY = start.y
        var maxZ = start.z
        for ((p, n) in mesh.ecken) {
            val q = normalToTangent(Direction(n.x, n.y, n.z))
            punkte.put(p.x).put(p.y).put(p.z).put(q.x).put(q.y).put(q.z).put(q.w)
            minX = minOf(minX, p.x)
            minY = minOf(minY, p.y)
            minZ = minOf(minZ, p.z)
            maxX = maxOf(maxX, p.x)
            maxY = maxOf(maxY, p.y)
            maxZ = maxOf(maxZ, p.z)
        }
        grenzen = Box(
            (minX + maxX) / 2, (minY + maxY) / 2, (minZ + maxZ) / 2,
            (maxX - minX) / 2, (maxY - minY) / 2, (maxZ - minZ) / 2,
        )
        for (index in mesh.indizes) indizes.put(index.toShort())
        punkte.flip()
        indizes.flip()
    }

    fun knoten(engine: Engine, material: MaterialInstance): RenderableNode {
        val schritt = 7 * Float.SIZE_BYTES
        val vb = VertexBuffer.Builder().bufferCount(1).vertexCount(punkte.remaining() / 7)
            .attribute(VertexBuffer.VertexAttribute.POSITION, 0, VertexBuffer.AttributeType.FLOAT3, 0, schritt)
            // Für das einfarbige Material genügt die XY-Projektion als UV0 im selben Puffer.
            .attribute(VertexBuffer.VertexAttribute.UV0, 0, VertexBuffer.AttributeType.FLOAT2, 0, schritt)
            .attribute(VertexBuffer.VertexAttribute.TANGENTS, 0, VertexBuffer.AttributeType.FLOAT4, 3 * Float.SIZE_BYTES, schritt)
            .normalized(VertexBuffer.VertexAttribute.TANGENTS)
            .build(engine)
        vb.setBufferAt(engine, 0, punkte)
        val ib = IndexBuffer.Builder().indexCount(indizes.remaining()).bufferType(IndexBuffer.Builder.IndexType.USHORT)
            .build(engine)
        ib.setBuffer(engine, indizes)
        return object : RenderableNode(
            engine = engine, primitiveCount = 1, boundingBox = grenzen, materialInstances = listOf(material),
            builder = { geometry(0, RenderableManager.PrimitiveType.TRIANGLES, vb, ib) },
        ) {
            override fun destroy() {
                super.destroy()
                engine.safeDestroyVertexBuffer(vb)
                engine.safeDestroyIndexBuffer(ib)
            }
        }
    }
}
