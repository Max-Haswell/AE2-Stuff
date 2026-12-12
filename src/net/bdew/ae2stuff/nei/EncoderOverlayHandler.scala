/*
 * Copyright (c) bdew, 2014 - 2015
 * https://github.com/bdew/ae2stuff
 *
 * This mod is distributed under the terms of the Minecraft Mod Public
 * License 1.0, or MMPL. Please check the contents of the license located in
 * http://bdew.net/minecraft-mod-public-license/
 */

package net.bdew.ae2stuff.nei

import java.util

import codechicken.nei.api.IOverlayHandler
import codechicken.nei.recipe.IRecipeHandler
import net.bdew.ae2stuff.AE2Stuff
import net.bdew.ae2stuff.network.{MsgSetRecipe3, NetHandler}
import net.bdew.lib.nbt._
import net.bdew.lib.network.NBTHelper
import net.minecraft.client.gui.inventory.GuiContainer
import net.minecraft.item.ItemStack
import net.minecraft.nbt.NBTTagCompound
import net.minecraftforge.oredict.OreDictionary

import scala.collection.JavaConversions._

object EncoderOverlayHandler extends IOverlayHandler {
  // Ванильный 1.7.10 жёстко ограничивает custom payload 32767 байтами
  // (C17PacketCustomPayload бросает IllegalArgumentException при превышении),
  // а bdlib не разбивает и не проверяет размер сообщений. Тот же бюджет, что и
  // у визуализатора (items/visualiser/data.scala MAX_PACKET_BYTES), оставляет
  // запас на сериализационный оверхед Java-serialization вокруг byte[].
  private final val MaxPayloadBytes = 30720

  private def recipeNbt(stacks: Map[Int, List[NBTTagCompound]]): NBTTagCompound = {
    val data = new NBTTagCompound
    for (i <- 0 until 9)
      data.setList(i.toString, stacks.getOrElse(i, List.empty))
    data
  }

  private def payloadBytes(data: NBTTagCompound): Int =
    NBTHelper.toBytes(data).length

  private def halveLists(stacks: Map[Int, List[NBTTagCompound]]): Map[Int, List[NBTTagCompound]] =
    stacks.map { case (k, v) => k -> v.take(math.max(1, v.length / 2)) }

  override def overlayRecipe(firstGui: GuiContainer, recipe: IRecipeHandler, recipeIndex: Int, shift: Boolean) {
    if (recipe == null) return
    val items = recipe.getIngredientStacks(recipeIndex)
    if (items == null) return
    val stacks = (for {
      pStack <- items if pStack != null && pStack.items != null
      x = (pStack.relx - 25) / 18
      y = (pStack.rely - 6) / 18
      if x >= 0 && x < 3 && y >= 0 && y < 3
    } yield {
      val expanded = pStack.items.toList.filter(s => s != null && s.getItem != null).flatMap { stack =>
        if (stack.getItemDamage == OreDictionary.WILDCARD_VALUE && stack.getMaxDamage < stack.getItemDamage) {
          val sub = new util.ArrayList[ItemStack]()
          try {
            stack.getItem.getSubItems(stack.getItem, null, sub)
          } catch {
            case _: Throwable =>
          }
          val validSub = sub.toList.filter(s => s != null && s.getItem != null)
          if (validSub.nonEmpty) validSub :+ stack else List(stack)
        } else {
          List(stack)
        }
      }
      val list = expanded.take(64).map { stack =>
        val copy = stack.copy()
        copy.stackSize = 1
        NBT.from(copy.writeToNBT _)
      }
      (y * 3 + x) -> list
    }).toMap
    // Рецепт с wildcard-ингредиентами даёт до 9×64 предметов с NBT — легко больше
    // 32767 байт, что уронило бы отправку (IllegalArgumentException на C17).
    // Урезаем списки альтернатив вдвое за итерацию, пока payload не влезет:
    // findMatchingRecipeStack на сервере ищет по списку любую альтернативу,
    // поэтому урезанный список лишь сужает поиск, но не ломает подстановку.
    var trimmed = stacks
    var size = payloadBytes(recipeNbt(trimmed))
    if (size > MaxPayloadBytes) {
      while (size > MaxPayloadBytes) {
        val halved = halveLists(trimmed)
        if (halved == trimmed) return // резать нечего (по 1 предмету), а всё ещё не влезает
        trimmed = halved
        size = payloadBytes(recipeNbt(trimmed))
      }
      AE2Stuff.logDebug("NEI recipe payload oversized, alternatives trimmed to %d bytes", size)
    }
    NetHandler.sendToServer(new MsgSetRecipe3(recipeNbt(trimmed)))
  }
}
