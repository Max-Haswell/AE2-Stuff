/*
 * Copyright (c) bdew, 2014 - 2015
 * https://github.com/bdew/ae2stuff
 *
 * This mod is distributed under the terms of the Minecraft Mod Public
 * License 1.0, or MMPL. Please check the contents of the license located in
 * http://bdew.net/minecraft-mod-public-license/
 */

package net.bdew.ae2stuff.machines.wireless

import java.util

import appeng.api.AEApi
import appeng.api.networking.{GridFlags, IGridConnection}
import net.bdew.ae2stuff.AE2Stuff
import net.bdew.ae2stuff.grid.{GridTile, VariableIdlePower}
import net.bdew.lib.block.BlockRef
import net.bdew.lib.data.base.{TileDataSlots, UpdateKind}
import net.bdew.lib.multiblock.data.DataSlotPos
import net.minecraft.block.Block
import net.minecraft.item.ItemStack
import net.minecraft.world.World

class TileWireless extends TileDataSlots with GridTile with VariableIdlePower {
  val cfg = MachineWireless

  val link = DataSlotPos("link", this).setUpdate(UpdateKind.SAVE, UpdateKind.WORLD)

  var connection: IGridConnection = null

  def myPos = BlockRef.fromTile(this)

  def isLinked = link.isDefined

  def getLink: Option[TileWireless] =
    link.filter(p => worldObj != null && worldObj.blockExists(p.x, p.y, p.z))
      .flatMap(_.getTile[TileWireless](worldObj))

  override def getFlags = util.EnumSet.of(GridFlags.DENSE_CAPACITY)

  serverTick.listen(() => {
    if (connection == null && link.isDefined) {
      try {
        if (!setupConnection()) {
          // Партнёр не смог переподключиться. Если его чанк загружен, а взаимного
          // линка там уже нет (блок разобрали, пока наш чанк был выгружен, — doUnlink
          // тогда не смог почистить нашу сторону, либо его линк стёрт) — чистим
          // устаревший линк вместо вечного ретрая. Только собственное состояние:
          // AE2-соединения партнёра (он мог переподключиться к другому) не трогаем.
          // Чанк партнёра не загружен — ждём: он может вернуться.
          val target = link.get
          if (worldObj.getChunkProvider.chunkExists(target.x >> 4, target.z >> 4)) {
            val partnerOk = getLink.exists(_.link.contains(myPos))
            if (!partnerOk) {
              link := None
              setIdlePowerUse(0D)
              setActiveMetadata(this, active = false)
            }
          }
        }
      } catch {
        case t: Throwable =>
          AE2Stuff.logWarnException("Failed setting up wireless link %s <-> %s: %s", t, myPos, link.get, t.getMessage)
          doUnlink()
      }
    }
  })

  def doLink(other: TileWireless): Boolean = {
    if (other != null && other != this && this.link.isEmpty && other.link.isEmpty) {
      other.link.set(myPos)
      link.set(other.myPos)
      if (setupConnection()) {
        true
      } else {
        other.link := None
        this.link := None
        false
      }
    } else false
  }

  def doUnlink(): Unit = {
    breakConnection()
    getLink foreach { that =>
      that.link := None
    }
    this.link := None
  }

  def setupConnection(): Boolean = {
    getLink foreach { that =>
      if (that != this && that.link.contains(myPos)) {
        this.ensureInitialized()
        that.ensureInitialized()
        if (this.getNode != null && that.getNode != null) {
          if (this.connection != null) {
            this.connection.destroy()
            this.connection = null
          }
          if (that.connection != null && that.connection != this.connection) {
            that.connection.destroy()
            that.connection = null
          }
          connection = AEApi.instance().createGridConnection(this.getNode, that.getNode)
          that.connection = connection
          val dx = this.xCoord - that.xCoord
          val dy = this.yCoord - that.yCoord
          val dz = this.zCoord - that.zCoord
          val distSq = dx.toDouble * dx + dy.toDouble * dy + dz.toDouble * dz
          val totalPower = cfg.powerBase + cfg.powerDistanceMultiplier * distSq
          val halfPower = totalPower / 2D
          this.setIdlePowerUse(halfPower)
          that.setIdlePowerUse(halfPower)
          setActiveMetadata(this, active = true)
          setActiveMetadata(that, active = true)
          return true
        }
      }
    }
    false
  }

  private def setActiveMetadata(te: TileWireless, active: Boolean): Unit = {
    val meta = if (active) 1 else 0
    if (te.worldObj != null && !te.worldObj.isRemote && te.worldObj.blockExists(te.xCoord, te.yCoord, te.zCoord)) {
      if (te.worldObj.getBlockMetadata(te.xCoord, te.yCoord, te.zCoord) != meta)
        te.worldObj.setBlockMetadataWithNotify(te.xCoord, te.yCoord, te.zCoord, meta, 3)
    }
  }

  def breakConnection(): Unit = {
    if (connection != null)
      connection.destroy()
    connection = null
    setIdlePowerUse(0D)
    getLink foreach { other =>
      if (other.connection != null)
        other.connection.destroy()
      other.connection = null
      other.setIdlePowerUse(0D)
      setActiveMetadata(other, active = false)
    }
    setActiveMetadata(this, active = false)
  }

  override def invalidate(): Unit = {
    breakConnection()
    super.invalidate()
  }

  override def onChunkUnload(): Unit = {
    breakConnection()
    super.onChunkUnload()
  }

  override def getMachineRepresentation: ItemStack = new ItemStack(BlockWireless)

  override def shouldRefresh(oldBlock: Block, newBlock: Block, oldMeta: Int, newMeta: Int, world: World, x: Int, y: Int, z: Int): Boolean =
    newBlock != BlockWireless
}
