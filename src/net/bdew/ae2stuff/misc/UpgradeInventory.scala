/*
 * Copyright (c) bdew, 2014 - 2015
 * https://github.com/bdew/ae2stuff
 *
 * This mod is distributed under the terms of the Minecraft Mod Public
 * License 1.0, or MMPL. Please check the contents of the license located in
 * http://bdew.net/minecraft-mod-public-license/
 */

package net.bdew.ae2stuff.misc

import appeng.api.config.Upgrades
import appeng.api.implementations.items.IUpgradeModule
import net.bdew.ae2stuff.grid.SleepableTile
import net.bdew.lib.data.DataSlotInventory
import net.bdew.lib.data.base.{TileDataSlots, UpdateKind}
import net.bdew.lib.items.ItemUtils
import net.minecraft.item.ItemStack
import net.minecraft.nbt.NBTTagCompound

class UpgradeInventory(name: String, parent: TileDataSlots, size: Int, kinds: Set[Upgrades]) extends DataSlotInventory(name, parent, size) {
  override def getInventoryStackLimit() = 1
  override def isItemValidForSlot(slot: Int, stack: ItemStack): Boolean =
    if (stack != null && stack.getItem.isInstanceOf[IUpgradeModule]) {
      val upType = stack.getItem.asInstanceOf[IUpgradeModule].getType(stack)
      upType != null && kinds.contains(upType)
    } else false

  var cards = Map.empty[Upgrades, Int].withDefaultValue(0)

  def updateUpgradeCounts(): Unit = {
    val found = for {
      stack <- inv if stack != null && stack.getItem.isInstanceOf[IUpgradeModule]
      upType = stack.getItem.asInstanceOf[IUpgradeModule].getType(stack) if upType != null
    } yield upType
    cards = found.groupBy(identity).map { case (k, v) => k -> v.length }.withDefaultValue(0)
  }

  override def load(t: NBTTagCompound, kind: UpdateKind.Value): Unit = {
    super.load(t, kind)
    updateUpgradeCounts()
  }

  override def markDirty(): Unit = {
    updateUpgradeCounts()
    if (parent.isInstanceOf[SleepableTile])
      parent.asInstanceOf[SleepableTile].wakeup()
    super.markDirty()
  }

  def dropInventory(): Unit = {
    if (parent.getWorldObj != null && !parent.getWorldObj.isRemote) {
      for (stack <- inv if stack != null) {
        ItemUtils.throwItemAt(parent.getWorldObj, parent.xCoord, parent.yCoord, parent.zCoord, stack)
      }
      inv = new Array[ItemStack](inv.length)
      updateUpgradeCounts()
    }
  }
}
