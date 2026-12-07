/*
 * Copyright (c) bdew, 2014 - 2015
 * https://github.com/bdew/ae2stuff
 *
 * This mod is distributed under the terms of the Minecraft Mod Public
 * License 1.0, or MMPL. Please check the contents of the license located in
 * http://bdew.net/minecraft-mod-public-license/
 */

package net.bdew.ae2stuff

import java.io.{File, FileOutputStream, OutputStreamWriter}
import java.nio.charset.StandardCharsets

import appeng.api.definitions.IItemDefinition
import appeng.api.util.{AEColor, AEColoredItemDefinition}
import com.google.common.base.Optional
import net.bdew.lib.recipes.gencfg.{ConfigSection, GenericConfigLoader, GenericConfigParser}
import net.bdew.lib.recipes.{RecipeLoader, RecipeParser, RecipesHelper, StackRef}
import net.minecraft.item.ItemStack

object Tuning extends ConfigSection

object TuningLoader {

  case class StackMaterial(name: String) extends StackRef

  case class StackPart(name: String) extends StackRef

  case class StackPartColored(name: String, color: String) extends StackRef

  case class CndMachineEnabled(name: String) extends net.bdew.lib.recipes.Condition

  class Parser extends RecipeParser with GenericConfigParser {
    def specMaterial = "M" ~> ":" ~> ident ^^ StackMaterial
    def specPart = "P" ~> ":" ~> ident ^^ StackPart
    def specPartColored = "C" ~> ":" ~> ident ~ "/" ~ ident ^^ { case name ~ sl ~ color => StackPartColored(name, color) }
    override def spec = specMaterial | specPart | specPartColored | super.spec

    def cndMachineEnabled = "MachineEnabled" ~> str ^^ CndMachineEnabled
    override def condition = cndMachineEnabled | super.condition
  }

  val loader = new RecipeLoader with GenericConfigLoader {
    val cfgStore = Tuning
    override def newParser() = new Parser

    val materials = AE2Defs.materials
    val parts = AE2Defs.parts

    def getOptionalStack(s: Optional[ItemStack], name: String): ItemStack = {
      if (s != null && s.isPresent && s.get() != null)
        s.get()
      else
        error("Unable to resolve %s", name)
    }

    override def resolveCondition(cond: net.bdew.lib.recipes.Condition): Boolean = cond match {
      case CndMachineEnabled(name) =>
        val machines = Tuning.getOrAddSection("Machines")
        machines.hasValue(name) && {
          val sec = machines.getSection(name)
          sec.hasValue("Enabled") && sec.getBoolean("Enabled")
        }
      case _ => super.resolveCondition(cond)
    }

    override def getConcreteStack(s: StackRef, cnt: Int) = s match {
      case StackMaterial(name) =>
        val defn = try AE2Defs.material(name) catch { case _: Throwable => error("Unknown AE2 material '%s' in %s", name, s.toString) }
        if (!defn.isInstanceOf[IItemDefinition]) error("Invalid AE2 material '%s' in %s", name, s.toString)
        getOptionalStack(defn.asInstanceOf[IItemDefinition].maybeStack(cnt), s.toString)
      case StackPart(name) =>
        val defn = try AE2Defs.part(name) catch { case _: Throwable => error("Unknown AE2 part '%s' in %s", name, s.toString) }
        if (!defn.isInstanceOf[IItemDefinition]) error("Invalid AE2 part '%s' in %s", name, s.toString)
        getOptionalStack(defn.asInstanceOf[IItemDefinition].maybeStack(cnt), s.toString)
      case StackPartColored(name, colorName) =>
        val color = try AEColor.valueOf(colorName) catch { case _: IllegalArgumentException => error("Unknown AE2 color '%s' in %s", colorName, s.toString) }
        val defn = try AE2Defs.part(name) catch { case _: Throwable => error("Unknown AE2 colored part '%s' in %s", name, s.toString) }
        if (!defn.isInstanceOf[AEColoredItemDefinition]) error("AE2 part '%s' is not colored in %s", name, s.toString)
        val stack = defn.asInstanceOf[AEColoredItemDefinition].stack(color, cnt)
        if (stack != null) stack else error("Unable to resolve %s", s.toString)
      case _ => super.getConcreteStack(s, cnt)
    }
  }

  def loadDelayed() = loader.processRecipeStatements()

  def loadConfigFiles() {
    if (!AE2Stuff.configDir.exists()) {
      AE2Stuff.configDir.mkdirs()
      val nl = System.getProperty("line.separator")
      val readme = new File(AE2Stuff.configDir, "readme.txt")
      val f = new OutputStreamWriter(new FileOutputStream(readme), StandardCharsets.UTF_8)
      try {
        f.write("Any .cfg files in this directory will be loaded after the internal configuration, in alphabetic order" + nl)
        f.write("Files in 'overrides' directory with matching names can be used to override internal configuration" + nl)
      } finally {
        f.close()
      }
    }

    RecipesHelper.loadConfigs(
      modName = "AE2 Stuff",
      listResource = "/assets/ae2stuff/config/files.lst",
      configDir = AE2Stuff.configDir,
      resBaseName = "/assets/ae2stuff/config/",
      loader = loader)
  }
}
