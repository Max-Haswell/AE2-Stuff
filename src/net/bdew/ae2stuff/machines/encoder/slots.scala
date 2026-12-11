/*
 * Copyright (c) bdew, 2014 - 2015
 * https://github.com/bdew/ae2stuff
 *
 * This mod is distributed under the terms of the Minecraft Mod Public
 * License 1.0, or MMPL. Please check the contents of the license located in
 * http://bdew.net/minecraft-mod-public-license/
 */

package net.bdew.ae2stuff.machines.encoder

import net.bdew.lib.gui.SlotClickable
import net.bdew.lib.items.ItemUtils
import net.minecraft.entity.player.EntityPlayer
import net.minecraft.inventory.{IInventory, Slot}
import net.minecraft.item.ItemStack

class SlotFakeCrafting(inv: IInventory, slot: Int, x: Int, y: Int, onChanged: () => Unit) extends Slot(inv, slot, x, y) with SlotClickable {
  override def canTakeStack(p: EntityPlayer) = false
  override def isItemValid(s: ItemStack) = false

  override def onClick(button: Int, mods: Int, player: EntityPlayer) = {
    val sourceOpt: Option[ItemStack] = mods match {
      case 0 | 1 | 5 =>
        Some(player.inventory.getItemStack)
      case 2 if button >= 0 && button < 9 =>
        Some(player.inventory.getStackInSlot(button))
      case _ =>
        None
    }

    sourceOpt.foreach { src =>
      val newStack = if (src != null) {
        val stackCopy = src.copy()
        stackCopy.stackSize = 1
        stackCopy
      } else {
        null
      }

      if (!ItemStack.areItemStacksEqual(newStack, inventory.getStackInSlot(slot))) {
        inventory.setInventorySlotContents(slot, newStack)
        onChanged()
      }
    }

    player.inventory.getItemStack
  }
}

class SlotFakeCraftingResult(inv: IInventory, slot: Int, x: Int, y: Int) extends Slot(inv, slot, x, y) {
  override def canTakeStack(p: EntityPlayer) = false
  override def isItemValid(s: ItemStack) = false
}

class SlotFakeEncodedPattern(inv: TileEncoder, slot: Int, x: Int, y: Int) extends Slot(inv, slot, x, y) with SlotClickable {
  override def canTakeStack(p: EntityPlayer) = false
  override def isItemValid(s: ItemStack) = false

  override def onClick(button: Int, mods: Int, player: EntityPlayer) = {
    val encoded = inv.getStackInSlot(slot)
    if (encoded != null && inv.getStackInSlot(inv.slots.patterns) != null) {
      if (mods == 0) {
        if (player.inventory.getItemStack == null) {
          player.inventory.setItemStack(encoded.copy())
          inv.decrStackSize(inv.slots.patterns, 1)
        }
      } else if (mods == 1) {
        // Кладём только в основной инвентарь игрока: mainInventory 1.7.10 = 36 слотов
        // (хотбар 0..8 догоняет отдельно ниже); броня хранится отдельным массивом и не затрагивается
        var rem = ItemUtils.addStackToSlots(encoded.copy(), player.inventory, 9 until player.inventory.mainInventory.length, true)
        if (rem != null)
          rem = ItemUtils.addStackToSlots(rem, player.inventory, 0 until 9, true)
        if (rem == null)
          inv.decrStackSize(inv.slots.patterns, 1)
      }
    }
    player.inventory.getItemStack
  }
}
