package net.bdew.ae2stuff.misc

import cpw.mods.fml.common.eventhandler.SubscribeEvent
import cpw.mods.fml.common.gameevent.TickEvent
import cpw.mods.fml.relauncher.{Side, SideOnly}
import net.bdew.lib.{Client, Misc}
import net.bdew.lib.helpers.ChatHelper._
import net.minecraft.event.ClickEvent
import net.minecraft.util.{ChatComponentText, EnumChatFormatting}

/**
 * Client-side notifier: shows a chat message with a clickable link
 * when the update checker has found a newer release.
 * Registered only on the client, from AE2Stuff.initClient().
 */
@SideOnly(Side.CLIENT)
object UpdateNotifyHandler {
  def init(): Unit = {
    cpw.mods.fml.common.FMLCommonHandler.instance().bus().register(this)
  }

  private var notified = false

  @SubscribeEvent
  def onClientTick(ev: TickEvent.ClientTickEvent): Unit = {
    if (ev.phase != TickEvent.Phase.END) return
    if (notified || !UpdateChecker.checkCompleted) return
    val player = Client.player
    if (player == null) return // still on the main menu - wait until the player joins a world
    notified = true
    UpdateChecker.availableUpdate foreach {
      case (newV, curV) =>
        player.addChatMessage(
          L("ae2stuff.update.available", C(newV), C(curV)).setColor(Color.GOLD)
        )
        val link = new ChatComponentText(Misc.toLocal("ae2stuff.update.download"))
        link.getChatStyle
          .setColor(EnumChatFormatting.YELLOW)
          .setUnderlined(true)
          .setChatClickEvent(new ClickEvent(ClickEvent.Action.OPEN_URL, UpdateChecker.releasesUrl))
        player.addChatMessage(link)
    }
  }
}
