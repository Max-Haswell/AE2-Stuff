/*
 * Copyright (c) bdew, 2014 - 2015
 * https://github.com/bdew/ae2stuff
 *
 * This mod is distributed under the terms of the Minecraft Mod Public
 * License 1.0, or MMPL. Please check the contents of the license located in
 * http://bdew.net/minecraft-mod-public-license/
 */

package net.bdew.ae2stuff.items.visualiser

import cpw.mods.fml.common.FMLCommonHandler
import cpw.mods.fml.common.eventhandler.SubscribeEvent
import cpw.mods.fml.common.network.FMLNetworkEvent.{ClientConnectedToServerEvent, ClientDisconnectionFromServerEvent}
import net.bdew.ae2stuff.misc.{OverlayRenderHandler, WorldOverlayRenderer}
import net.bdew.ae2stuff.network.{MsgVisualisationData, NetHandler}
import net.bdew.lib.Client
import net.bdew.lib.block.BlockRef
import net.minecraft.client.renderer.Tessellator
import org.lwjgl.opengl.GL11

object VisualiserOverlayRender extends WorldOverlayRenderer {
  val SIZE = 0.2D

  // Доступ из двух потоков: clientChain-хендлер пишет из Netty-потока,
  // рендер и clearCache работают в главном клиентском треде — нужна @volatile
  // гарантия видимости (JMM), иначе рендер может не увидеть свежие данные.
  @volatile var currentLinks = new VisualisationData()
  @volatile var dense = Seq.empty[VLink]
  @volatile var normal = Seq.empty[VLink]

  var staticList = -1 // только render-тред
  @volatile var needListRefresh = true
  private var lastMode: VisualisationModes.Value = null // только render-тред
  @volatile private var lastBound: Option[(BlockRef, Int)] = None

  def init(): Unit = {
    FMLCommonHandler.instance().bus().register(this)
  }

  def clearCache(): Unit = {
    currentLinks = new VisualisationData()
    dense = Seq.empty
    normal = Seq.empty
    lastBound = None
    needListRefresh = true
  }

  @SubscribeEvent
  def onClientConnected(ev: ClientConnectedToServerEvent): Unit = clearCache()

  @SubscribeEvent
  def onClientDisconnected(ev: ClientDisconnectionFromServerEvent): Unit = clearCache()

  NetHandler.regClientHandler {
    case MsgVisualisationData(data) if data != null =>
      currentLinks = data
      val (dense1, normal1) = currentLinks.links.partition(_.flags.contains(VLinkFlags.DENSE))
      dense = dense1
      normal = normal1
      if (Client.player != null) {
        val held = Client.player.inventory.getCurrentItem
        if (held != null && held.getItem == ItemVisualiser && ItemVisualiser.hasLocation(held)) {
          lastBound = Some((ItemVisualiser.getLocation(held), ItemVisualiser.getDimension(held)))
        }
      }
      needListRefresh = true
  }

  def renderNodes(): Unit = {
    val tess = Tessellator.instance
    tess.startDrawing(GL11.GL_QUADS)

    for (node <- currentLinks.nodes) {
      val (r, g, b) =
        if (node.flags.contains(VNodeFlags.MISSING))
          (255, 0, 0)
        else if (node.flags.contains(VNodeFlags.DENSE))
          (255, 255, 0)
        else
          (0, 0, 255)

      // +Y
      tess.setColorRGBA(r, g, b, 255)
      tess.addVertex(node.x + 0.5D - SIZE, node.y + 0.5D + SIZE, node.z + 0.5D - SIZE)
      tess.addVertex(node.x + 0.5D - SIZE, node.y + 0.5D + SIZE, node.z + 0.5D + SIZE)
      tess.addVertex(node.x + 0.5D + SIZE, node.y + 0.5D + SIZE, node.z + 0.5D + SIZE)
      tess.addVertex(node.x + 0.5D + SIZE, node.y + 0.5D + SIZE, node.z + 0.5D - SIZE)

      // -Y
      tess.setColorRGBA(r / 2, g / 2, b / 2, 255)
      tess.addVertex(node.x + 0.5D - SIZE, node.y + 0.5D - SIZE, node.z + 0.5D + SIZE)
      tess.addVertex(node.x + 0.5D - SIZE, node.y + 0.5D - SIZE, node.z + 0.5D - SIZE)
      tess.addVertex(node.x + 0.5D + SIZE, node.y + 0.5D - SIZE, node.z + 0.5D - SIZE)
      tess.addVertex(node.x + 0.5D + SIZE, node.y + 0.5D - SIZE, node.z + 0.5D + SIZE)

      // +/- Z
      tess.setColorRGBA(r * 8 / 10, g * 8 / 10, b * 8 / 10, 255)
      tess.addVertex(node.x + 0.5D - SIZE, node.y + 0.5D - SIZE, node.z + 0.5D + SIZE)
      tess.addVertex(node.x + 0.5D + SIZE, node.y + 0.5D - SIZE, node.z + 0.5D + SIZE)
      tess.addVertex(node.x + 0.5D + SIZE, node.y + 0.5D + SIZE, node.z + 0.5D + SIZE)
      tess.addVertex(node.x + 0.5D - SIZE, node.y + 0.5D + SIZE, node.z + 0.5D + SIZE)
      tess.addVertex(node.x + 0.5D + SIZE, node.y + 0.5D - SIZE, node.z + 0.5D - SIZE)
      tess.addVertex(node.x + 0.5D - SIZE, node.y + 0.5D - SIZE, node.z + 0.5D - SIZE)
      tess.addVertex(node.x + 0.5D - SIZE, node.y + 0.5D + SIZE, node.z + 0.5D - SIZE)
      tess.addVertex(node.x + 0.5D + SIZE, node.y + 0.5D + SIZE, node.z + 0.5D - SIZE)

      // +/- X
      tess.setColorRGBA(r * 6 / 10, g * 6 / 10, b * 6 / 10, 255)
      tess.addVertex(node.x + 0.5D + SIZE, node.y + 0.5D + SIZE, node.z + 0.5D - SIZE)
      tess.addVertex(node.x + 0.5D + SIZE, node.y + 0.5D + SIZE, node.z + 0.5D + SIZE)
      tess.addVertex(node.x + 0.5D + SIZE, node.y + 0.5D - SIZE, node.z + 0.5D + SIZE)
      tess.addVertex(node.x + 0.5D + SIZE, node.y + 0.5D - SIZE, node.z + 0.5D - SIZE)
      tess.addVertex(node.x + 0.5D - SIZE, node.y + 0.5D - SIZE, node.z + 0.5D + SIZE)
      tess.addVertex(node.x + 0.5D - SIZE, node.y + 0.5D + SIZE, node.z + 0.5D + SIZE)
      tess.addVertex(node.x + 0.5D - SIZE, node.y + 0.5D + SIZE, node.z + 0.5D - SIZE)
      tess.addVertex(node.x + 0.5D - SIZE, node.y + 0.5D - SIZE, node.z + 0.5D - SIZE)
    }

    tess.draw()
  }

  def renderLinks(links: Seq[VLink], width: Float, onlyP2P: Boolean): Unit = {
    GL11.glLineWidth(width)
    val tess = Tessellator.instance
    tess.startDrawing(GL11.GL_LINES)

    for (link <- links if (!onlyP2P) || link.flags.contains(VLinkFlags.COMPRESSED)) {
      if (link.flags.contains(VLinkFlags.COMPRESSED)) {
        tess.setColorRGBA(255, 0, 255, 255)
      } else if (link.flags.contains(VLinkFlags.DENSE)) {
        tess.setColorRGBA(255, 255, 0, 255)
      } else {
        tess.setColorRGBA(0, 0, 255, 255)
      }

      tess.addVertex(link.node1.x + 0.5D, link.node1.y + 0.5D, link.node1.z + 0.5D)
      tess.addVertex(link.node2.x + 0.5D, link.node2.y + 0.5D, link.node2.z + 0.5D)
    }

    tess.draw()
  }

  val renderNodesModes = Set(VisualisationModes.NODES, VisualisationModes.FULL, VisualisationModes.NONUM)
  val renderLinksModes = Set(VisualisationModes.CHANNELS, VisualisationModes.FULL, VisualisationModes.NONUM, VisualisationModes.P2P)

  override def doRender(partialTicks: Float): Unit = {
    if (Client.player != null && Client.world != null) {
      val stack = Client.player.inventory.getCurrentItem
      if (stack != null && stack.getItem == ItemVisualiser && ItemVisualiser.hasLocation(stack)) {
        val dim = ItemVisualiser.getDimension(stack)
        if (dim != Client.world.provider.dimensionId) return

        val boundKey = Some((ItemVisualiser.getLocation(stack), dim))
        if (lastBound.isDefined && lastBound != boundKey) {
          clearCache()
          lastBound = boundKey
        }

        val mode = ItemVisualiser.getMode(stack)

        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_LINE_BIT | GL11.GL_CURRENT_BIT)

        GL11.glDisable(GL11.GL_LIGHTING)
        GL11.glDisable(GL11.GL_TEXTURE_2D)
        GL11.glDisable(GL11.GL_DEPTH_TEST)

        if (staticList == -1) {
          staticList = GL11.glGenLists(1)
          needListRefresh = true
        }

        if (needListRefresh || lastMode != mode) {
          needListRefresh = false
          lastMode = mode
          GL11.glNewList(staticList, GL11.GL_COMPILE)

          if (renderNodesModes.contains(mode))
            renderNodes()

          GL11.glEnable(GL11.GL_LINE_SMOOTH)
          GL11.glHint(GL11.GL_LINE_SMOOTH_HINT, GL11.GL_NICEST)

          if (renderLinksModes.contains(mode)) {
            renderLinks(dense, 16F, mode == VisualisationModes.P2P)
            renderLinks(normal, 4F, mode == VisualisationModes.P2P)
          }

          GL11.glEndList()
        }

        GL11.glCallList(staticList)

        // Labels are rendered every frame because they need to face the camera

        if (mode == VisualisationModes.FULL) {
          for (link <- currentLinks.links; ch = link.channels & 0xFF if ch > 0) {
            OverlayRenderHandler.renderFloatingText(ch.toString,
              (link.node1.x + link.node2.x) / 2D + 0.5D, (link.node1.y + link.node2.y) / 2D + 0.5D, (link.node1.z + link.node2.z) / 2D + 0.5D, 0xFFFFFF)
          }
        }

        GL11.glPopAttrib()
      }
    }
  }
}
