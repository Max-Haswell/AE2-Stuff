/*
 * Copyright (c) bdew, 2014 - 2015
 * https://github.com/bdew/ae2stuff
 *
 * This mod is distributed under the terms of the Minecraft Mod Public
 * License 1.0, or MMPL. Please check the contents of the license located in
 * http://bdew.net/minecraft-mod-public-license/
 */

package net.bdew.ae2stuff.grid

import java.util

import appeng.api.AEApi
import appeng.api.networking._
import appeng.api.networking.events.MENetworkEvent
import appeng.api.util.{AECableType, AEColor, DimensionalCoord}
import appeng.me.GridAccessException
import cpw.mods.fml.common.FMLCommonHandler
import net.bdew.lib.block.BlockKeepData
import net.bdew.lib.items.ItemUtils
import net.bdew.lib.tile.TileExtended
import net.bdew.lib.tile.inventory.BreakableInventoryTile
import net.minecraft.entity.player.EntityPlayer
import net.minecraft.item.ItemStack
import net.minecraft.nbt.NBTTagCompound
import net.minecraftforge.common.util.ForgeDirection

trait GridTile extends TileExtended with IGridHost with IGridBlock {
  var node: IGridNode = null
  var initialized = false
  private var cachedNodeTag: NBTTagCompound = null

  var placingPlayer: EntityPlayer = null

  def ensureInitialized(): Unit = {
    if (!initialized && getWorldObj != null && !getWorldObj.isRemote) {
      val n = getNode
      if (n != null) {
        if (placingPlayer != null) {
          n.setPlayerID(Security.getPlayerId(placingPlayer.getGameProfile))
          placingPlayer = null
        }
        n.updateState()
        initialized = true
      }
    }
  }

  serverTick.listen(() => {
    ensureInitialized()
  })

  persistSave.listen((tag) => {
    if (node != null) {
      node.saveToNBT("ae_node", tag)
      val snap = new NBTTagCompound
      node.saveToNBT("ae_node", snap)
      cachedNodeTag = snap
    } else if (cachedNodeTag != null && cachedNodeTag.hasKey("ae_node")) {
      tag.setTag("ae_node", cachedNodeTag.getCompoundTag("ae_node").copy())
    }
  })

  persistLoad.listen((tag) => {
    if (node != null) {
      node.destroy()
      node = null
    }
    if (tag.hasKey("ae_node")) {
      val snap = new NBTTagCompound
      snap.setTag("ae_node", tag.getCompoundTag("ae_node").copy())
      cachedNodeTag = snap
    } else {
      cachedNodeTag = null
    }
    if (FMLCommonHandler.instance().getEffectiveSide.isServer) {
      node = AEApi.instance().createGridNode(this)
      if (node != null && cachedNodeTag != null && cachedNodeTag.hasKey("ae_node"))
        node.loadFromNBT("ae_node", cachedNodeTag)
    }
    initialized = false
  })

  private def destroyGridNode(preserveSnapshot: Boolean): Unit = {
    if (node != null) {
      if (preserveSnapshot) {
        val snap = new NBTTagCompound
        node.saveToNBT("ae_node", snap)
        cachedNodeTag = snap
      } else {
        cachedNodeTag = null
      }
      node.destroy()
      node = null
      initialized = false
    } else if (!preserveSnapshot) {
      cachedNodeTag = null
    }
  }

  override def invalidate() {
    destroyGridNode(preserveSnapshot = false)
    super.invalidate()
  }

  override def onChunkUnload() {
    // В MC 1.7.10 ChunkProviderServer сначала вызывает onChunkUnload(), а затем writeToNBT():
    // сохраняем снимок узла AE2, чтобы не потерять playerID и настройки узла при сохранении чанка.
    destroyGridNode(preserveSnapshot = true)
    super.onChunkUnload()
  }

  def getNode = {
    if (getWorldObj == null || getWorldObj.isRemote) null
    else {
      if (node == null) {
        node = AEApi.instance().createGridNode(this)
        if (node != null && cachedNodeTag != null && cachedNodeTag.hasKey("ae_node"))
          node.loadFromNBT("ae_node", cachedNodeTag)
      }
      node
    }
  }

  def safePostEvent(ev: MENetworkEvent) = {
    try {
      val n = getNode
      if (n != null && n.getGrid != null) {
        n.getGrid.postEvent(ev)
        true
      } else false
    } catch {
      case _: GridAccessException => false
    }
  }

  // IGridHost
  override def getGridNode(p1: ForgeDirection) = getNode
  override def getCableConnectionType(p1: ForgeDirection) = AECableType.COVERED
  override def securityBreak() = {
    val block = getBlockType
    if (block != null && getWorldObj != null && !getWorldObj.isRemote) {
      val drop =
        if (block.isInstanceOf[BlockKeepData]) {
          block.asInstanceOf[BlockKeepData].getSavedBlock(getWorldObj, xCoord, yCoord, zCoord, getWorldObj.getBlockMetadata(xCoord, yCoord, zCoord))
        } else {
          if (this.isInstanceOf[BreakableInventoryTile])
            this.asInstanceOf[BreakableInventoryTile].dropItems()
          new ItemStack(block)
        }
      ItemUtils.throwItemAt(getWorldObj, xCoord, yCoord, zCoord, drop)
      getWorldObj.setBlockToAir(xCoord, yCoord, zCoord)
    }
  }

  // IGridBlock
  override def getIdlePowerUsage = 0
  override def getFlags = util.EnumSet.noneOf(classOf[GridFlags])
  override def getGridColor = AEColor.Transparent
  override def getConnectableSides = util.EnumSet.allOf(classOf[ForgeDirection])
  override def getMachine = this
  override def isWorldAccessible = true
  override def getLocation = new DimensionalCoord(this)

  // Needs to be implemented by subclass
  override def getMachineRepresentation: ItemStack

  // Default notifications do nothing
  override def onGridNotification(p1: GridNotification) {}
  override def setNetworkStatus(p1: IGrid, p2: Int) {}
  override def gridChanged() {}
}
