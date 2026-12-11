/*
 * Copyright (c) bdew, 2014 - 2015
 * https://github.com/bdew/ae2stuff
 *
 * This mod is distributed under the terms of the Minecraft Mod Public
 * License 1.0, or MMPL. Please check the contents of the license located in
 * http://bdew.net/minecraft-mod-public-license/
 */

package net.bdew.ae2stuff.items.visualiser

import java.io._

import net.bdew.ae2stuff.AE2Stuff

object VNodeFlags extends Enumeration {
  val DENSE, MISSING = Value
}

object VLinkFlags extends Enumeration {
  val DENSE, COMPRESSED = Value
}

case class VNode(x: Int, y: Int, z: Int, flags: VNodeFlags.ValueSet)

case class VLink(node1: VNode, node2: VNode, channels: Byte, flags: VLinkFlags.ValueSet)

class VisualisationData(var nodes: Seq[VNode], var links: Seq[VLink]) extends Externalizable {
  def this() = this(Seq.empty, Seq.empty)

  override def readExternal(in: ObjectInput): Unit = {
    val ver = in.readInt()
    if (ver != VisualisationData.VERSION) {
      AE2Stuff.logWarn("Visualisation data version mismatch, expected %d, got %d - make sure client/server versions are not mismatched", VisualisationData.VERSION, ver)
    } else {
      val nodeCount = in.readInt()
      val linkCount = in.readInt()
      if (nodeCount < 0 || linkCount < 0 || nodeCount > VisualisationData.MAX_ELEMENTS || linkCount > VisualisationData.MAX_ELEMENTS) {
        AE2Stuff.logWarn("Visualisation data size out of bounds: nodes=%d, links=%d", nodeCount, linkCount)
        nodes = Seq.empty
        links = Seq.empty
        return
      }
      val validNodeMask = (1L << VNodeFlags.maxId) - 1L
      val validLinkMask = (1L << VLinkFlags.maxId) - 1L

      nodes = Vector.empty ++ (for (_ <- 0 until nodeCount) yield {
        val x = in.readInt()
        val y = in.readInt()
        val z = in.readInt()
        val f = (in.readByte() & 0xFFL) & validNodeMask
        VNode(x, y, z, VNodeFlags.ValueSet.fromBitMask(Array(f)))
      })

      links = (for (_ <- 0 until linkCount) yield {
        val n1 = in.readInt()
        val n2 = in.readInt()
        val c = in.readByte()
        val f = (in.readByte() & 0xFFL) & validLinkMask
        if (n1 >= 0 && n1 < nodes.size && n2 >= 0 && n2 < nodes.size)
          Some(VLink(nodes(n1), nodes(n2), c, VLinkFlags.ValueSet.fromBitMask(Array(f))))
        else
          None
      }).flatten
    }
  }

  override def writeExternal(out: ObjectOutput): Unit = {
    out.writeInt(VisualisationData.VERSION)
    out.writeInt(nodes.size)
    out.writeInt(links.size)
    for (n <- nodes) {
      out.writeInt(n.x)
      out.writeInt(n.y)
      out.writeInt(n.z)
      out.writeByte(n.flags.toBitMask(0).toByte)
    }

    val nodeMap = nodes.zipWithIndex.toMap

    for (l <- links) {
      out.writeInt(nodeMap(l.node1))
      out.writeInt(nodeMap(l.node2))
      out.writeByte(l.channels)
      out.writeByte(l.flags.toBitMask(0).toByte)
    }
  }
}

object VisualisationData {
  final val VERSION = 1
  final val MAX_ELEMENTS = 65536

  /** Приблизительный оверхед Java-сериализации (заголовок потока + дескрипторы классов) */
  final val SERIALIZED_OVERHEAD = 2048

  /** Vanilla 1.7.10 ограничивает custom payload 32767 байтами (short-длина в C17/S3F) —
    * берём запас: переполнение при отправке разрывает соединение игроку */
  final val MAX_PACKET_BYTES = 30720

  /** Оценка размера — ВЕРХНЯЯ граница: node = 3×int + flags(byte) = 13,
    * link = 2×int + channels(byte) + flags(byte) = 10;
    * реальный оверхед сериализации (~1 КБ: заголовок потока + дескрипторы)
    * меньше буфера SERIALIZED_OVERHEAD, поэтому estimate >= фактического размера */
  def estimatedSize(nodes: Int, links: Int): Int =
    nodes * 13 + links * 10 + SERIALIZED_OVERHEAD
}

object VisualisationModes extends Enumeration {
  val FULL, NODES, CHANNELS, NONUM, P2P = Value
}
