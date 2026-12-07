/*
 * Copyright (c) bdew, 2014 - 2015
 * https://github.com/bdew/ae2stuff
 *
 * This mod is distributed under the terms of the Minecraft Mod Public
 * License 1.0, or MMPL. Please check the contents of the license located in
 * http://bdew.net/minecraft-mod-public-license/
 */

package net.bdew.ae2stuff.machines.grower

import appeng.api.config.Upgrades
import appeng.api.implementations.items.IGrowableCrystal
import appeng.api.networking.GridNotification
import cpw.mods.fml.common.registry.GameRegistry
import net.bdew.ae2stuff.AE2Defs
import net.bdew.ae2stuff.grid.{GridTile, PoweredTile}
import net.bdew.ae2stuff.misc.UpgradeInventory
import net.bdew.lib.block.TileKeepData
import net.bdew.lib.data.base.TileDataSlots
import net.bdew.lib.items.ItemUtils
import net.bdew.lib.tile.inventory.{PersistentInventoryTile, SidedInventory}
import net.minecraft.block.Block
import net.minecraft.item.ItemStack
import net.minecraft.nbt.NBTTagCompound
import net.minecraft.world.World

class TileGrower extends TileDataSlots with GridTile with SidedInventory with PersistentInventoryTile with PoweredTile with TileKeepData {
  override def getSizeInventory = 3 * 9
  override def getMachineRepresentation = new ItemStack(BlockGrower)
  override def powerCapacity = MachineGrower.powerCapacity

  val upgrades = new UpgradeInventory("upgrades", this, 3, Set(Upgrades.SPEED))

  val redstoneDust = GameRegistry.findItem("minecraft", "redstone")
  val netherQuartz = GameRegistry.findItem("minecraft", "quartz")
  val chargedCertusQuartz = AE2Defs.materials.certusQuartzCrystalCharged()
  val fluixCrystal = AE2Defs.materials.fluixCrystal

  private def syncActivityMeta(active: Boolean): Unit = {
    if (worldObj != null && !worldObj.isRemote && worldObj.blockExists(xCoord, yCoord, zCoord)) {
      val targetMeta = if (active) 1 else 0
      if (worldObj.getBlockMetadata(xCoord, yCoord, zCoord) != targetMeta)
        worldObj.setBlockMetadataWithNotify(xCoord, yCoord, zCoord, targetMeta, 3)
    }
  }

  private def isPlainRedstone(s: ItemStack): Boolean =
    s != null && redstoneDust != null && s.getItem == redstoneDust && s.getItemDamage == 0

  private def isPlainQuartz(s: ItemStack): Boolean =
    s != null && netherQuartz != null && s.getItem == netherQuartz && s.getItemDamage == 0

  private def canFitFluix(fluixOut: ItemStack, consumedSlots: Set[Int]): Boolean = {
    val maxPerSlot = math.min(fluixOut.getMaxStackSize, getInventoryStackLimit)
    var freeSpace = 0
    var i = 0
    while (i < inv.length && freeSpace < fluixOut.stackSize) {
      val s = inv(i)
      if (s == null || (consumedSlots.contains(i) && s.stackSize <= 1)) {
        freeSpace += maxPerSlot
      } else if (ItemUtils.isSameItem(fluixOut, s) && s.stackSize < maxPerSlot) {
        freeSpace += (maxPerSlot - s.stackSize)
      }
      i += 1
    }
    freeSpace >= fluixOut.stackSize
  }

  serverTick.listen(() => {
    val ticks = math.max(1, MachineGrower.cycleTicks)
    if (getWorldObj.getTotalWorldTime % ticks == 0 && isAwake) {
      var hadWork = false
      var invChanged = false
      val speedCards = upgrades.cards(Upgrades.SPEED)
      val needPower = MachineGrower.cyclePower * (1 + speedCards)
      if (powerStored >= needPower) {
        for (slot <- 0 until getSizeInventory) {
          val stack = inv(slot)
          if (stack != null && stack.getItem.isInstanceOf[IGrowableCrystal]) {
            var ns = stack
            for (_ <- 0 to speedCards if ns != null && ns.getItem.isInstanceOf[IGrowableCrystal])
              ns = ns.getItem.asInstanceOf[IGrowableCrystal].triggerGrowth(ns)
            inv(slot) = ns
            hadWork = true
            invChanged = true
          }
        }
        val fluixOut = fluixCrystal.maybeStack(2).orNull()
        if (fluixOut != null) {
          for {
            (_, certPos) <- inv.zipWithIndex.find(x => x._1 != null && chargedCertusQuartz.isSameAs(x._1))
            (_, redstonePos) <- inv.zipWithIndex.find(x => isPlainRedstone(x._1))
            (_, netherPos) <- inv.zipWithIndex.find(x => isPlainQuartz(x._1))
            if canFitFluix(fluixOut, Set(certPos, redstonePos, netherPos))
          } {
            decrStackSize(certPos, 1)
            decrStackSize(netherPos, 1)
            decrStackSize(redstonePos, 1)
            ItemUtils.addStackToSlots(fluixOut.copy(), this, 0 until getSizeInventory, false)
            hadWork = true
          }
        }
      }
      if (invChanged) {
        markDirty()
      }
      if (hadWork) {
        powerStored -= needPower
      } else {
        sleep()
      }
      syncActivityMeta(isAwake)
      requestPowerIfNeeded()
    }
  })

  override def afterTileBreakSave(t: NBTTagCompound): NBTTagCompound = {
    t.removeTag("ae_node")
    t
  }

  override def onGridNotification(p1: GridNotification): Unit = {
    wakeup()
  }

  override def markDirty(): Unit = {
    wakeup()
    super.markDirty()
  }

  allowSided = true

  override def getIdlePowerUsage = MachineGrower.idlePowerDraw

  override def isItemValidForSlot(slot: Int, stack: ItemStack) =
    stack != null && stack.getItem != null && (
      stack.getItem.isInstanceOf[IGrowableCrystal]
        || isPlainQuartz(stack)
        || isPlainRedstone(stack)
        || chargedCertusQuartz.isSameAs(stack)
      )

  override def canExtractItem(slot: Int, stack: ItemStack, side: Int) = !isItemValidForSlot(slot, stack)

  override def shouldRefresh(oldBlock: Block, newBlock: Block, oldMeta: Int, newMeta: Int, world: World, x: Int, y: Int, z: Int) = oldBlock != newBlock
}
