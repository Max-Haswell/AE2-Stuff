/*
 * Copyright (c) bdew, 2014 - 2015
 * https://github.com/bdew/ae2stuff
 *
 * This mod is distributed under the terms of the Minecraft Mod Public
 * License 1.0, or MMPL. Please check the contents of the license located in
 * http://bdew.net/minecraft-mod-public-license/
 */

package net.bdew.ae2stuff.misc

import appeng.api.implementations.guiobjects.INetworkTool
import appeng.api.implementations.items.IUpgradeModule
import net.bdew.lib.gui.{BaseContainer, SlotValidating}
import net.bdew.lib.items.ItemUtils
import net.minecraft.entity.player.EntityPlayer
import net.minecraft.inventory.{IInventory, Slot}
import net.minecraft.item.ItemStack
import net.minecraft.tileentity.TileEntity

trait ContainerUpgradeable extends BaseContainer {
  var netToolSlot: Option[Int] = None
  var netToolObj: Option[INetworkTool] = None
  var upgradeInventory: IInventory = null

  def hasToolbox = netToolObj.isDefined

  // Сторона сетки открытого Network Tool (3 для обычного, 5 для Advanced),
  // 0 - если инструменты нет в инвентаре игрока.
  def toolboxSize: Int = netToolObj.fold(0)(nt => math.max(1, nt.getSize()))

  def initUpgradeable(te: TileEntity, upgradeInventory: IInventory, player: EntityPlayer, baseX: Int, baseY: Int,
                      astc: (Slot) => Unit, advBaseX: Int = baseX, advBaseY: Int = baseY): Unit = {
    this.upgradeInventory = upgradeInventory
    netToolSlot = UpgradeableHelper.findNetworktoolStack(player)
    netToolObj = netToolSlot flatMap (x => UpgradeableHelper.getNetworkToolObj(player, player.inventory.getStackInSlot(x), te))

    // Блокируем сам слот открытого Network Tool на уровне Slot, чтобы моды сортировки
    // (InventoryBogoSorter / InventoryTweaks) не могли переместить открытый инструмент.
    for (ntIdx <- netToolSlot) {
      for (idx <- 0 until inventorySlots.size()) {
        val existing = getSlot(idx)
        if (existing != null && existing.isSlotInInventory(player.inventory, ntIdx)) {
          val locked = new Slot(existing.inventory, existing.getSlotIndex, existing.xDisplayPosition, existing.yDisplayPosition) {
            override def canTakeStack(p: EntityPlayer): Boolean = false
            override def isItemValid(s: ItemStack): Boolean = false
          }
          locked.slotNumber = existing.slotNumber
          inventorySlots.asInstanceOf[java.util.List[Slot]].set(idx, locked)
        }
      }
    }

    // Сетка слотов размером size x size, как в AE2 rv3 (ContainerUpgradeable):
    // yBias для инструментов больше 3x3 учтён в advBaseX/advBaseY вызывающей стороной.
    netToolObj foreach { nt =>
      val size = toolboxSize
      val gridX = if (size == 3) baseX else advBaseX
      val gridY = if (size == 3) baseY else advBaseY
      for (v <- 0 until size; u <- 0 until size) {
        astc(new SlotValidating(nt, u + v * size, gridX + u * 18, gridY + v * 18))
      }
    }
  }

  override def func_94530_a(stack: ItemStack, slot: Slot): Boolean = {
    if (slot != null && netToolSlot.exists(slot.isSlotInInventory(slot.inventory, _))) return false
    super.func_94530_a(stack, slot)
  }

  override def transferStackInSlot(player: EntityPlayer, slot: Int): ItemStack = {
    if (slot < 0 || slot >= inventorySlots.size()) return null
    val clickedSlot = getSlot(slot)
    if (clickedSlot == null || !clickedSlot.canTakeStack(player)) return null
    if (netToolSlot.exists(clickedSlot.isSlotInInventory(player.inventory, _))) return null

    val stack = clickedSlot.getStack
    if (netToolObj.contains(clickedSlot.inventory)) {
      // Moving from the net tool - move into upgrades inv
      clickedSlot.putStack(ItemUtils.addStackToSlots(stack, upgradeInventory, 0 until upgradeInventory.getSizeInventory, true))
    } else if (stack != null && stack.getItem.isInstanceOf[IUpgradeModule] && stack.getItem.asInstanceOf[IUpgradeModule].getType(stack) != null) {
      // Is an upgrade
      if (clickedSlot.inventory != upgradeInventory) {
        // If it's not in upgrade inventory try to move it there
        clickedSlot.putStack(ItemUtils.addStackToSlots(stack, upgradeInventory, 0 until upgradeInventory.getSizeInventory, true))
      } else if (netToolObj.isDefined) {
        // Otherwise if we have a network tool, move it there
        clickedSlot.putStack(ItemUtils.addStackToSlots(stack, netToolObj.get, 0 until netToolObj.get.getSizeInventory, true))
      } else {
        // Otherwise let the default handler move it to player inventory
        super.transferStackInSlot(player, slot)
      }
    } else {
      // Otherwise let the default handler work
      super.transferStackInSlot(player, slot)
    }
    null
  }

  override def slotClick(slotNum: Int, button: Int, modifiers: Int, player: EntityPlayer): ItemStack = {
    if (slotNum >= 0 && slotNum < inventorySlots.size() && netToolSlot.isDefined) {
      val slot = getSlot(slotNum)
      if (slot != null && slot.isSlotInInventory(player.inventory, netToolSlot.get))
        return null
    }
    if (modifiers == 2 && netToolSlot.contains(button)) return null
    super.slotClick(slotNum, button, modifiers, player)
  }
}
