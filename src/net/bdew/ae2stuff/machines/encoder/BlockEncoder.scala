/*
 * Copyright (c) bdew, 2014 - 2015
 * https://github.com/bdew/ae2stuff
 *
 * This mod is distributed under the terms of the Minecraft Mod Public
 * License 1.0, or MMPL. Please check the contents of the license located in
 * http://bdew.net/minecraft-mod-public-license/
 */

package net.bdew.ae2stuff.machines.encoder

import cpw.mods.fml.relauncher.{Side, SideOnly}
import net.bdew.ae2stuff.AE2Stuff
import net.bdew.ae2stuff.misc.{BlockWrenchable, MachineMaterial}
import net.bdew.lib.Misc
import net.bdew.lib.block.{BlockKeepData, HasTE, SimpleBlock}
import net.bdew.lib.helpers.ChatHelper._
import net.bdew.lib.rotate.{IconType, RotatableTileBlock}
import net.minecraft.client.renderer.texture.IIconRegister
import net.minecraft.entity.EntityLivingBase
import net.minecraft.entity.player.EntityPlayer
import net.minecraft.item.ItemStack
import net.minecraft.util.IIcon
import net.minecraft.world.{IBlockAccess, World}
import net.minecraftforge.common.util.ForgeDirection

object BlockEncoder extends SimpleBlock("Encoder", MachineMaterial) with HasTE[TileEncoder] with RotatableTileBlock with BlockWrenchable with BlockKeepData {
  override val TEClass = classOf[TileEncoder]

  setHardness(1)

  // Meta хранит только индикатор активности (0/1) — в предмете он не нужен:
  // без переопределения разбор активной машины давал предмет с damage=1
  // (не стакался с обычными и ставился с meta=1 до первого тика)
  override def damageDropped(meta: Int) = 0

  var sideIcon: IIcon = null
  var topIconOn: IIcon = null
  var topIconOff: IIcon = null

  override def getIcon(meta: Int, kind: IconType.Value): IIcon =
    if (kind == IconType.FRONT)
      if (meta == 1)
        topIconOn
      else
        topIconOff
    else
      sideIcon

  override def setFacing(world: World, x: Int, y: Int, z: Int, facing: ForgeDirection): Unit =
    Misc.asInstanceOpt(world.getTileEntity(x, y, z), TEClass).foreach(_.rotation := facing)

  override def getFacing(world: IBlockAccess, x: Int, y: Int, z: Int): ForgeDirection =
    Misc.asInstanceOpt(world.getTileEntity(x, y, z), TEClass)
      .flatMap(te => Option(te.rotation).flatMap(r => Option(r.value)))
      .getOrElse(getDefaultFacing)

  override def getSavedBlock(world: World, x: Int, y: Int, z: Int, metadata: Int): ItemStack = {
    val stack = new ItemStack(getItemDropped(metadata, world.rand, 0), 1, damageDropped(metadata))
    Misc.asInstanceOpt(world.getTileEntity(x, y, z), TEClass).foreach(_.saveToItem(stack))
    stack
  }

  override def restoreTileEntity(world: World, x: Int, y: Int, z: Int, is: ItemStack, player: EntityPlayer): Unit =
    Misc.asInstanceOpt(world.getTileEntity(x, y, z), TEClass).foreach(_.loadFromItem(is))

  @SideOnly(Side.CLIENT)
  override def registerBlockIcons(reg: IIconRegister) {
    sideIcon = reg.registerIcon(Misc.iconName(modId, name, "side"))
    blockIcon = sideIcon
    topIconOn = reg.registerIcon(Misc.iconName(modId, name, "top_on"))
    topIconOff = reg.registerIcon(Misc.iconName(modId, name, "top_off"))
  }

  override def onBlockActivatedReal(world: World, x: Int, y: Int, z: Int, player: EntityPlayer, side: Int, xOffs: Float, yOffs: Float, zOffs: Float): Boolean = {
    val te = Misc.asInstanceOpt(world.getTileEntity(x, y, z), TEClass).orNull
    if (te != null && te.getNode != null && te.getNode.isActive) {
      if (canPlayerModifyBlock(world, x, y, z, player)) {
        player.openGui(AE2Stuff, MachineEncoder.guiId, world, x, y, z)
      } else {
        player.addChatMessage(L("ae2stuff.wireless.tool.security.player").setColor(Color.RED))
      }
    } else {
      player.addChatMessage(L("ae2stuff.error.not_connected").setColor(Color.RED))
    }
    true
  }

  override def onBlockPlacedBy(world: World, x: Int, y: Int, z: Int, player: EntityLivingBase, stack: ItemStack) {
    super.onBlockPlacedBy(world, x, y, z, player, stack)
    if (player.isInstanceOf[EntityPlayer])
      Misc.asInstanceOpt(world.getTileEntity(x, y, z), TEClass).foreach(_.placingPlayer = player.asInstanceOf[EntityPlayer])
  }
}
