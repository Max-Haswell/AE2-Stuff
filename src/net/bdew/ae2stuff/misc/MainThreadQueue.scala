package net.bdew.ae2stuff.misc

import java.util.concurrent.ConcurrentLinkedQueue

import cpw.mods.fml.common.eventhandler.SubscribeEvent
import cpw.mods.fml.common.gameevent.TickEvent
import net.bdew.ae2stuff.AE2Stuff

/**
 * Defers actions from network threads to the server main thread.
 *
 * bdlib's NetChannel invokes packet handlers on the Netty IO thread
 * (the same way FML's own SimpleNetworkWrapper does in 1.7.10, where no
 * cross-thread scheduling API exists yet), while tile entities and
 * inventories must only be mutated from the main thread. Packet handlers
 * put their work here; it is drained at the end of every server tick,
 * so container checks (openContainer / canInteractWith) are re-evaluated
 * on the main thread with fresh state.
 */
object MainThreadQueue {
  private val queue = new ConcurrentLinkedQueue[() => Unit]()

  def enqueue(action: () => Unit): Unit = queue.add(action)

  /** Сбрасывает неотработанные действия — вызывается при старте/остановке сервера,
    * чтобы на интегрированном сервере действия из старого мира не исполнились в новом */
  def clear(): Unit = queue.clear()

  def init(): Unit = {
    cpw.mods.fml.common.FMLCommonHandler.instance().bus().register(this)
  }

  @SubscribeEvent
  def onServerTick(ev: TickEvent.ServerTickEvent): Unit = {
    if (ev.phase == TickEvent.Phase.END) {
      var action = queue.poll()
      while (action != null) {
        try action.apply()
        catch {
          case t: Throwable =>
            AE2Stuff.logErrorException("Error executing deferred packet action", t)
        }
        action = queue.poll()
      }
    }
  }
}
