/*
 * Copyright (c) bdew, 2014 - 2015
 * https://github.com/bdew/ae2stuff
 *
 * This mod is distributed under the terms of the Minecraft Mod Public
 * License 1.0, or MMPL. Please check the contents of the license located in
 * http://bdew.net/minecraft-mod-public-license/
 */

package net.bdew.ae2stuff.items.visualiser

import java.util
import java.util.Locale

import appeng.api.config.SecurityPermissions
import appeng.api.networking.{GridFlags, IGridConnection, IGridHost, IGridNode}
import cpw.mods.fml.relauncher.{Side, SideOnly}
import net.bdew.ae2stuff.AE2Stuff
import net.bdew.ae2stuff.grid.Security
import net.bdew.ae2stuff.misc.{ItemLocationStore, MainThreadQueue}
import net.bdew.ae2stuff.network.{MsgVisualisationData, MsgVisualisationMode, NetHandler}
import net.bdew.lib.Misc
import net.bdew.lib.block.BlockRef
import net.bdew.lib.helpers.ChatHelper._
import net.bdew.lib.items.SimpleItem
import net.minecraft.entity.Entity
import net.minecraft.entity.player.{EntityPlayer, EntityPlayerMP}
import net.minecraft.item.ItemStack
import net.minecraft.nbt.NBTTagCompound
import net.minecraft.util.EnumChatFormatting
import net.minecraft.world.World
import net.minecraftforge.common.util.ForgeDirection

object ItemVisualiser extends SimpleItem("Visualiser") with ItemLocationStore {
  setMaxStackSize(1)

  /** Предупреждение о слишком большой сети логируется один раз за запуск */
  private var oversizeWarned = false

  val modes: List[VisualisationModes.Value] = List(
    VisualisationModes.FULL,
    VisualisationModes.NODES,
    VisualisationModes.CHANNELS,
    VisualisationModes.NONUM,
    VisualisationModes.P2P
  )

  private def findGridNode(host: IGridHost, preferredSide: ForgeDirection = ForgeDirection.UNKNOWN): Option[IGridNode] =
    (Seq(preferredSide, ForgeDirection.UNKNOWN) ++ ForgeDirection.VALID_DIRECTIONS)
      .distinct
      .flatMap(dir => Option(host.getGridNode(dir)))
      .headOption

  override def onItemUse(stack: ItemStack, player: EntityPlayer, world: World, x: Int, y: Int, z: Int, side: Int, xOff: Float, yOff: Float, zOff: Float): Boolean = {
    val pos = BlockRef(x, y, z)
    pos.getTile[IGridHost](world) match {
      case Some(host) =>
        if (!world.isRemote) {
          val dir = ForgeDirection.getOrientation(side)
          val canAccess = findGridNode(host, dir).forall { node =>
            Security.playerHasPermission(node.getGrid, Security.getPlayerId(player), SecurityPermissions.BUILD)
          }
          if (canAccess) {
            setLocation(stack, pos, world.provider.dimensionId)
            VisualiserPlayerTracker.reset(player)
            player.addChatMessage(L("ae2stuff.visualiser.bound", pos.x.toString, pos.y.toString, pos.z.toString).setColor(Color.GREEN))
          } else {
            player.addChatMessage(L("ae2stuff.wireless.tool.security.player").setColor(Color.RED))
          }
        }
        true
      case None =>
        false
    }
  }

  def getMode(stack: ItemStack) = {
    if (stack != null && stack.hasTagCompound) {
      val id = stack.getTagCompound.getByte("mode").toInt
      if (id >= 0 && id < VisualisationModes.maxId)
        VisualisationModes(id)
      else
        VisualisationModes.FULL
    } else
      VisualisationModes.FULL
  }

  def setMode(stack: ItemStack, mode: VisualisationModes.Value) = {
    if (stack != null && mode != null) {
      if (!stack.hasTagCompound) stack.setTagCompound(new NBTTagCompound)
      stack.getTagCompound.setByte("mode", mode.id.toByte)
    }
  }

  NetHandler.regServerHandler {
    case (MsgVisualisationMode(mode), player) =>
      MainThreadQueue.enqueue { () =>
        if (mode != null && modes.contains(mode) &&
          player.inventory.getCurrentItem != null && player.inventory.getCurrentItem.getItem == this) {
          setMode(player.inventory.getCurrentItem, mode)

          player.addChatMessage(L("ae2stuff.visualiser.set", L("ae2stuff.visualiser.mode." + mode.toString.toLowerCase(Locale.US)).setColor(Color.YELLOW)))
        }
      }
  }

  override def onUpdate(stack: ItemStack, world: World, entity: Entity, slot: Int, active: Boolean): Unit = {
    if (!active || world.isRemote || !entity.isInstanceOf[EntityPlayerMP]) return

    val player = entity.asInstanceOf[EntityPlayerMP]
    if (stack == null || player.inventory.getCurrentItem != stack || !hasLocation(stack)) return

    val dim = getDimension(stack)
    val loc = getLocation(stack)

    if (dim == world.provider.dimensionId && world.blockExists(loc.x, loc.y, loc.z) && VisualiserPlayerTracker.needToUpdate(player, loc, dim)) {
      for {
        host <- loc.getTile[IGridHost](world)
        node <- findGridNode(host)
        grid <- Option(node.getGrid)
        if Security.playerHasPermission(grid, Security.getPlayerId(player), SecurityPermissions.BUILD)
      } {
        import scala.collection.JavaConversions._
        var connections = Set.empty[IGridConnection]
        val nodes = (for (gNode <- grid.getNodes if gNode != null && gNode.getGridBlock != null) yield {
          val block = gNode.getGridBlock
          val nLoc = block.getLocation
          if (block.isWorldAccessible && nLoc != null && nLoc.isInWorld(world)) {
            if (gNode.getConnections != null)
              connections ++= gNode.getConnections
            var flags = VNodeFlags.ValueSet.empty
            if (!gNode.meetsChannelRequirements()) flags += VNodeFlags.MISSING
            if (gNode.hasFlag(GridFlags.DENSE_CAPACITY)) flags += VNodeFlags.DENSE
            Some(gNode -> VNode(nLoc.x, nLoc.y, nLoc.z, flags))
          } else None
        }).flatten.toMap

        val connList = for {
          c <- connections if c != null
          n1 <- nodes.get(c.a())
          n2 <- nodes.get(c.b()) if n1 != n2
        } yield {
          var flags = VLinkFlags.ValueSet.empty
          if (c.a().hasFlag(GridFlags.DENSE_CAPACITY) && c.b().hasFlag(GridFlags.DENSE_CAPACITY)) flags += VLinkFlags.DENSE
          if (c.a().hasFlag(GridFlags.CANNOT_CARRY_COMPRESSED) && c.b().hasFlag(GridFlags.CANNOT_CARRY_COMPRESSED)) flags += VLinkFlags.COMPRESSED
          val clampedChannels = math.min(math.max(c.getUsedChannels, 0), 255).toByte
          VLink(n1, n2, clampedChannels, flags)
        }

        val data = new VisualisationData(nodes.values.toList, connList.toList)
        // Огромные сети не влезают в vanilla-лимит 32767 байт на custom payload —
        // отправка такого пакета разорвала бы соединение игроку. Пропускаем с предупреждением в лог.
        if (VisualisationData.estimatedSize(data.nodes.size, data.links.size) <= VisualisationData.MAX_PACKET_BYTES)
          NetHandler.sendTo(MsgVisualisationData(data), player)
        else if (!oversizeWarned) {
          oversizeWarned = true
          AE2Stuff.logWarn(
            "Visualiser: network at %d,%d,%d is too large to visualize (%d nodes, %d links) - skipping update",
            loc.x, loc.y, loc.z, data.nodes.size, data.links.size
          )
        }
      }
    }
  }

  @SideOnly(Side.CLIENT)
  override def addInformation(stack: ItemStack, player: EntityPlayer, list: util.List[_], extended: Boolean): Unit = {
    val strings = list.asInstanceOf[util.List[String]]
    strings.add("%s %s%s".format(
      Misc.toLocal("ae2stuff.visualiser.mode"),
      EnumChatFormatting.YELLOW,
      Misc.toLocal("ae2stuff.visualiser.mode." + getMode(stack).toString.toLowerCase(Locale.US))
    ))
  }

}
