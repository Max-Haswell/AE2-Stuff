/*
 * Copyright (c) bdew, 2014 - 2015
 * https://github.com/bdew/ae2stuff
 *
 * This mod is distributed under the terms of the Minecraft Mod Public
 * License 1.0, or MMPL. Please check the contents of the license located in
 * http://bdew.net/minecraft-mod-public-license/
 */

package net.bdew.ae2stuff.network

import net.bdew.ae2stuff.items.visualiser.{VisualisationData, VisualisationModes}
import net.bdew.lib.network.NBTTagCompoundSerialize

// MsgSetRecipe/MsgSetRecipe2 (legacy, AE2Stuff <= 0.4.x) удалены:
// их вложенные scala-коллекции не проходят allowlist-фильтр десериализации
// bdlib >= 1.9.4.109-GTNH (SerializedMessageCodec, enforce=yes по умолчанию),
// поэтому эти сообщения всё равно не могли быть декодированы и обработаны.

case class MsgSetRecipe3(recipe: NBTTagCompoundSerialize) extends NetHandler.Message

case class MsgSetLock(slot: String, lock: Boolean) extends NetHandler.Message

case class MsgVisualisationData(data: VisualisationData) extends NetHandler.Message

case class MsgVisualisationMode(mode: VisualisationModes.Value) extends NetHandler.Message