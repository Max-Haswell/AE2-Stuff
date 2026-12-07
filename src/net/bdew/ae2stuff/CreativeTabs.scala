/*
 * Copyright (c) bdew, 2014 - 2015
 * https://github.com/bdew/ae2stuff
 *
 * This mod is distributed under the terms of the Minecraft Mod Public
 * License 1.0, or MMPL. Please check the contents of the license located in
 * http://bdew.net/minecraft-mod-public-license/
 */

package net.bdew.ae2stuff

import net.bdew.ae2stuff.items.visualiser.ItemVisualiser
import net.bdew.ae2stuff.machines.encoder.BlockEncoder
import net.bdew.ae2stuff.machines.grower.BlockGrower
import net.bdew.ae2stuff.machines.inscriber.BlockInscriber
import net.bdew.ae2stuff.machines.wireless.BlockWireless
import net.bdew.lib.CreativeTabContainer
import net.minecraft.init.Items
import net.minecraft.item.Item

object CreativeTabs extends CreativeTabContainer {
  private def findTabIcon: Item =
    Seq(
      Item.getItemFromBlock(BlockEncoder),
      Item.getItemFromBlock(BlockGrower),
      Item.getItemFromBlock(BlockInscriber),
      Item.getItemFromBlock(BlockWireless),
      ItemVisualiser,
      Items.quartz
    ).find(_ != null).get

  val main = new Tab("bdew.ae2stuff", findTabIcon)
}
