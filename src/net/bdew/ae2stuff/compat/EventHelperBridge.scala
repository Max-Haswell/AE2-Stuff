/*
 * Copyright (c) bdew, 2014 - 2015
 * https://github.com/bdew/ae2stuff
 *
 * This mod is distributed under the terms of the Minecraft Mod Public
 * License 1.0, or MMPL. Please check the contents of the license located in
 * http://bdew.net/minecraft-mod-public-license/
 */

package net.bdew.ae2stuff.compat

import java.lang.reflect.Method

import cpw.mods.fml.common.Loader
import net.bdew.ae2stuff.AE2Stuff
import net.minecraft.entity.player.EntityPlayer
import net.minecraft.world.World

/**
 * Мягкая интеграция с EventHelper (серверный мод защиты территорий,
 * https://github.com/Max-Haswell/EventHelper).
 *
 * Разбор наших машин гаечным ключом (sneak + wrench) и CoFH dismantleBlock
 * не проходят через ванильный tryHarvestBlock, поэтому плагины приватов
 * (WorldGuard / GriefPreventionPlus) их не видят. Через EventHelper мы
 * спрашиваем разрешение напрямую: EventUtils.cantBreak поднимает
 * Bukkit BlockBreakEvent и возвращает true, если плагины запретили.
 *
 * Зависимость от класса не компиляционная: рефлексия, и если EventHelper
 * отсутствует в сборке - проверки просто пропускаются (false = разрешено).
 */
object EventHelperBridge {
  private var cantBreakMethod: Method = null
  private var errorLogged = false

  init()

  private def init(): Unit = try {
    if (Loader.isModLoaded("EventHelper")) {
      val cls = Class.forName("com.gamerforea.eventhelper.util.EventUtils", true, getClass.getClassLoader)
      cantBreakMethod = cls.getMethod("cantBreak",
        classOf[EntityPlayer], classOf[World],
        java.lang.Integer.TYPE, java.lang.Integer.TYPE, java.lang.Integer.TYPE)
      AE2Stuff.logInfo("EventHelper detected, dismantling machines will respect area protection")
    }
  } catch {
    case t: Throwable =>
      // System.err, а не логгер: init может выполниться до того, как AE2Stuff.log установлен
      System.err.println("[AE2Stuff] EventHelper integration failed to initialize, area protection will not be checked when dismantling machines: " + t)
  }

  /**
   * true, если плагины приватов запрещают игроку удаление блока
   * (то есть ломать машину нельзя). Если EventHelper не установлен -
   * всегда false, мод работает как раньше.
   */
  def cantBreak(player: EntityPlayer, world: World, x: Int, y: Int, z: Int): Boolean = {
    if (cantBreakMethod == null || player == null || world == null || world.isRemote) return false
    try {
      java.lang.Boolean.TRUE.equals(
        cantBreakMethod.invoke(null, player, world,
          x.asInstanceOf[AnyRef], y.asInstanceOf[AnyRef], z.asInstanceOf[AnyRef]))
    } catch {
      case t: Throwable =>
        // Fail-closed, как и сам EventHelper: отказ проверки безопасности
        // блокирует действие, а не пропускает его.
        if (!errorLogged) {
          AE2Stuff.logErrorException("EventHelper call failed, blocking machine dismantling for safety", t)
          errorLogged = true
        }
        true
    }
  }
}
