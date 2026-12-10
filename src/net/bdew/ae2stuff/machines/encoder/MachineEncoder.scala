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
import net.bdew.ae2stuff.misc.MainThreadQueue
import net.bdew.ae2stuff.network.{MsgSetRecipe, MsgSetRecipe2, MsgSetRecipe3, NetHandler}
import net.bdew.lib.Misc
import net.bdew.lib.gui.GuiProvider
import net.bdew.lib.machine.Machine
import net.minecraft.entity.player.EntityPlayer
import net.minecraft.item.ItemStack
import net.minecraft.nbt.NBTTagCompound
import net.minecraft.util.{ChatComponentText, ChatStyle, EnumChatFormatting}

object MachineEncoder extends Machine("Encoder", BlockEncoder) with GuiProvider {
  override def guiId = 1
  override type TEClass = TileEncoder

  lazy val idlePowerDraw = math.max(0D, tuning.getDouble("IdlePower"))

  @SideOnly(Side.CLIENT)
  override def getGui(te: TEClass, player: EntityPlayer) = new GuiEncoder(new ContainerEncoder(te, player))
  override def getContainer(te: TEClass, player: EntityPlayer) = new ContainerEncoder(te, player)

  import net.bdew.lib.nbt._

  NetHandler.regServerHandler {
    case (MsgSetRecipe(_), player) =>
      player.addChatMessage(new ChatComponentText("Your client version of AE2 Stuff is outdated, please update")
        .setChatStyle(new ChatStyle().setColor(EnumChatFormatting.RED)))

    case (MsgSetRecipe2(recipe), player) =>
      MainThreadQueue.enqueue { () =>
        Misc.asInstanceOpt(player.openContainer, classOf[ContainerEncoder])
          .filter(_.canInteractWith(player))
          .foreach { cont =>
            val map = Option(recipe).getOrElse(Map.empty)
            for ((slotNum, recIdx) <- cont.te.slots.recipe.zipWithIndex) {
              val items = map.getOrElse(recIdx, List.empty).take(64).flatMap(s => Option(s).flatMap(x => Option(x.stack))).filter(_.getItem != null)
              if (items.nonEmpty)
                cont.te.setInventorySlotContents(slotNum, cont.te.findMatchingRecipeStack(items))
              else
                cont.te.setInventorySlotContents(slotNum, null)
            }
            cont.updateRecipe()
          }
      }

    case (MsgSetRecipe3(data), player) =>
      MainThreadQueue.enqueue { () =>
        Misc.asInstanceOpt(player.openContainer, classOf[ContainerEncoder])
          .filter(_.canInteractWith(player))
          .foreach { cont =>
            for ((slotNum, recIdx) <- cont.te.slots.recipe.zipWithIndex) {
              val items =
                if (data != null && data.tag != null)
                  data.tag.getList[NBTTagCompound](recIdx.toString).take(64).flatMap(t => Option(ItemStack.loadItemStackFromNBT(t))).filter(_.getItem != null)
                else
                  Seq.empty
              if (items.nonEmpty)
                cont.te.setInventorySlotContents(slotNum, cont.te.findMatchingRecipeStack(items))
              else
                cont.te.setInventorySlotContents(slotNum, null)
            }
            cont.updateRecipe()
          }
      }
  }
}
