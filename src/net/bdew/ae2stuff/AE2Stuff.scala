/*
 * Copyright (c) bdew, 2014 - 2015
 * https://github.com/bdew/ae2stuff
 *
 * This mod is distributed under the terms of the Minecraft Mod Public
 * License 1.0, or MMPL. Please check the contents of the license located in
 * http://bdew.net/minecraft-mod-public-license/
 */

package net.bdew.ae2stuff

import java.io.File

import cpw.mods.fml.common.Mod
import cpw.mods.fml.common.Mod.EventHandler
import cpw.mods.fml.common.event._
import cpw.mods.fml.common.network.NetworkRegistry
import cpw.mods.fml.relauncher.{Side, SideOnly}
import net.bdew.ae2stuff.compat.WrenchRegistry
import net.bdew.ae2stuff.items.visualiser.{VisualiserOverlayRender, VisualiserPlayerTracker}
import net.bdew.ae2stuff.machines.wireless.WirelessOverlayRender
import net.bdew.ae2stuff.misc.{Icons, MainThreadQueue, MouseEventHandler, OverlayRenderHandler, UpdateChecker, UpdateNotifyHandler}
import net.bdew.ae2stuff.network.NetHandler
import net.bdew.lib.Event
import net.bdew.lib.gui.GuiHandler
import net.minecraft.entity.player.EntityPlayer
import net.minecraft.world.World
import org.apache.logging.log4j.Logger

  // AE2 rv3-GTNH публикует версии вида "rv3-beta-1107-GTNH". В Maven-семантике
  // ComparableVersion "beta" - известный pre-release-квалификатор, поэтому
  // "rv3-beta-N-GTNH" < "rv3": нижняя граница должна быть "rv3-beta", иначе
  // диапазон отвергал бы сами сборки rv3. Без границы вообще проходили бы
  // rv2-сборки оригинального AE2, которые падали бы в рантайме (rv3-only API).
  @Mod(modid = AE2Stuff.modId, version = "AE2STUFF_VER", name = "AE2 Stuff", dependencies = "required-after:appliedenergistics2@[rv3-beta,);required-after:bdlib@[BDLIB_VER,)", modLanguage = "scala")
object AE2Stuff {
  var log: Logger = null
  var instance = this

  final val modId = "ae2stuff"
  final val channel = "bdew.ae2stuff"

  var configDir: File = null

  /** Mod version from @Mod metadata (e.g. "0.5.1.23"); null before preInit */
  var version: String = null

  val guiHandler = new GuiHandler {
    override def getServerGuiElement(ID: Int, player: EntityPlayer, world: World, x: Int, y: Int, z: Int): AnyRef =
      try {
        GUIs.get(ID).map(_.getContainer(world.getTileEntity(x, y, z), player)).orNull
      } catch {
        case e: ClassCastException =>
          logWarnException("TileEntity mismatch while opening server GUI %d at (%d,%d,%d)", e, ID, x, y, z)
          null
      }

    override def getClientGuiElement(ID: Int, player: EntityPlayer, world: World, x: Int, y: Int, z: Int): AnyRef =
      try {
        GUIs.get(ID).map(_.getGui(world.getTileEntity(x, y, z), player)).orNull
      } catch {
        case e: ClassCastException =>
          logWarnException("TileEntity mismatch while opening client GUI %d at (%d,%d,%d)", e, ID, x, y, z)
          null
      }
  }

  def logDebug(msg: String, args: Any*) = log.debug(msg.format(args: _*))
  def logInfo(msg: String, args: Any*) = log.info(msg.format(args: _*))
  def logWarn(msg: String, args: Any*) = log.warn(msg.format(args: _*))
  def logError(msg: String, args: Any*) = log.error(msg.format(args: _*))
  def logWarnException(msg: String, t: Throwable, args: Any*) = log.warn(msg.format(args: _*), t)
  def logErrorException(msg: String, t: Throwable, args: Any*) = log.error(msg.format(args: _*), t)

  @EventHandler
  def preInit(event: FMLPreInitializationEvent) {
    log = event.getModLog
    version = event.getModMetadata.version
    configDir = new File(event.getModConfigurationDirectory, "AE2Stuff")
    TuningLoader.loadConfigFiles()
    Machines.load()
    Items.load()
  }

  @SideOnly(Side.CLIENT)
  private def initClient(): Unit = {
    Icons.init()
    OverlayRenderHandler.register(WirelessOverlayRender)
    OverlayRenderHandler.register(VisualiserOverlayRender)
    VisualiserOverlayRender.init()
    MouseEventHandler.init()
    UpdateNotifyHandler.init()
  }

  @EventHandler
  def init(event: FMLInitializationEvent) {
    NetworkRegistry.INSTANCE.registerGuiHandler(this, guiHandler)
    NetHandler.init()
    if (event.getSide == Side.CLIENT) {
      initClient()
    }
    VisualiserPlayerTracker.init()
    MainThreadQueue.init()
    WrenchRegistry.init()
    FMLInterModComms.sendMessage("Waila", "register", "net.bdew.ae2stuff.waila.WailaHandler.loadCallback")
  }

  val onPostInit = Event[FMLPostInitializationEvent]

  @EventHandler
  def postInit(event: FMLPostInitializationEvent) {
    TuningLoader.loadDelayed()
    onPostInit.trigger(event)
    UpdateChecker.checkAsync()
  }

  @EventHandler
  def onServerStarting(event: FMLServerStartingEvent): Unit = {
    VisualiserPlayerTracker.clear()
    MainThreadQueue.clear()
  }

  @EventHandler
  def onServerStopped(event: FMLServerStoppedEvent): Unit = {
    VisualiserPlayerTracker.clear()
    MainThreadQueue.clear()
  }
}
