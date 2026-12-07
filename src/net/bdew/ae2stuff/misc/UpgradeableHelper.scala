/*
 * Copyright (c) bdew, 2014 - 2015
 * https://github.com/bdew/ae2stuff
 *
 * This mod is distributed under the terms of the Minecraft Mod Public
 * License 1.0, or MMPL. Please check the contents of the license located in
 * http://bdew.net/minecraft-mod-public-license/
 */

package net.bdew.ae2stuff.misc

import appeng.api.implementations.guiobjects.{IGuiItem, INetworkTool}
import appeng.api.implementations.items.INetworkToolItem
import net.minecraft.entity.player.EntityPlayer
import net.minecraft.item.ItemStack
import net.minecraft.tileentity.TileEntity

object UpgradeableHelper {
  // Как в AE2 rv3 (ContainerUpgradeable): инструментом считается любой предмет,
  // реализующий INetworkToolItem - это покрывает и обычный Network Tool,
  // и расширенный Advanced Network Tool (сетка 5x5 вместо 3x3).
  def isNetworkTool(is: ItemStack) =
    is != null && is.getItem != null && is.getItem.isInstanceOf[INetworkToolItem]

  def getNetworkToolObj(player: EntityPlayer, is: ItemStack, te: TileEntity): Option[INetworkTool] =
    for {
      stack <- Option(is)
      tile <- Option(te)
      item <- Option(stack.getItem) if item.isInstanceOf[IGuiItem]
      obj <- Option(item.asInstanceOf[IGuiItem].getGuiObject(stack, tile.getWorldObj, player, tile.xCoord, tile.yCoord, tile.zCoord))
      if obj.isInstanceOf[INetworkTool]
    } yield obj.asInstanceOf[INetworkTool]

  def findNetworktoolStack(player: EntityPlayer) = (for {
    i <- 0 until player.inventory.mainInventory.length
    stack <- Option(player.inventory.getStackInSlot(i))
    if isNetworkTool(stack)
  } yield i).headOption
}
