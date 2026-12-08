package net.bdew.ae2stuff.misc

import java.util

import appeng.api.config.SecurityPermissions
import cofh.api.block.IDismantleable
import cpw.mods.fml.common.Optional
import net.bdew.ae2stuff.compat.EventHelperBridge
import net.bdew.ae2stuff.compat.WrenchRegistry
import net.bdew.ae2stuff.grid.{GridTile, Security}
import net.bdew.lib.Misc
import net.bdew.lib.block.BlockKeepData
import net.bdew.lib.helpers.ChatHelper._
import net.bdew.lib.items.ItemUtils
import net.bdew.lib.tile.inventory.BreakableInventoryTile
import net.minecraft.block.Block
import net.minecraft.entity.player.EntityPlayer
import net.minecraft.item.ItemStack
import net.minecraft.world.World

@Optional.Interface(modid = "CoFHAPI|block", iface = "cofh.api.block.IDismantleable")
trait BlockWrenchable extends Block with IDismantleable {
  def canPlayerModifyBlock(world: World, x: Int, y: Int, z: Int, player: EntityPlayer): Boolean = {
    if (player == null) return true
    Misc.asInstanceOpt(world.getTileEntity(x, y, z), classOf[GridTile]).forall { te =>
      val node = te.getNode
      node == null || Security.playerHasPermission(node.getGrid, Security.getPlayerId(player), SecurityPermissions.BUILD)
    }
  }

  override def dismantleBlock(player: EntityPlayer, world: World, x: Int, y: Int, z: Int, returnDrops: Boolean): util.ArrayList[ItemStack] = {
    val ret = new util.ArrayList[ItemStack]()
    if (world.isRemote || !canPlayerModifyBlock(world, x, y, z, player) ||
      EventHelperBridge.cantBreak(player, world, x, y, z)) return ret

    val item =
      if (this.isInstanceOf[BlockKeepData]) {
        this.asInstanceOf[BlockKeepData].getSavedBlock(world, x, y, z, world.getBlockMetadata(x, y, z))
      } else {
        val te = world.getTileEntity(x, y, z)

        if (te != null && te.isInstanceOf[BreakableInventoryTile])
          te.asInstanceOf[BreakableInventoryTile].dropItems()

        new ItemStack(this)
      }

    world.setBlockToAir(x, y, z)

    if (returnDrops)
      ret.add(item)
    else
      ItemUtils.throwItemAt(world, x, y, z, item)

    ret
  }

  override def canDismantle(player: EntityPlayer, world: World, x: Int, y: Int, z: Int): Boolean =
    canPlayerModifyBlock(world, x, y, z, player) && !EventHelperBridge.cantBreak(player, world, x, y, z)

  def hasBlockGui: Boolean = true

  def onBlockActivatedReal(world: World, x: Int, y: Int, z: Int, player: EntityPlayer, side: Int, xOffs: Float, yOffs: Float, zOffs: Float): Boolean

  final override def onBlockActivated(world: World, x: Int, y: Int, z: Int, player: EntityPlayer, side: Int, xOffs: Float, yOffs: Float, zOffs: Float): Boolean = {
    if (super.onBlockActivated(world, x, y, z, player, side, xOffs, yOffs, zOffs)) return true
    if (player.isSneaking) {
      for {
        stack <- Option(player.inventory.getCurrentItem)
        wrench <- WrenchRegistry.findWrench(player, stack, x, y, z)
      } {
        if (!world.isRemote) {
          if (!canPlayerModifyBlock(world, x, y, z, player)) {
            player.addChatMessage(L("ae2stuff.wireless.tool.security.player").setColor(Color.RED))
          } else if (EventHelperBridge.cantBreak(player, world, x, y, z)) {
            player.addChatMessage(L("ae2stuff.error.protected").setColor(Color.RED))
          } else {
            wrench.doWrench(player, stack, x, y, z)
            world.func_147480_a(x, y, z, true) // destroyBlock
          }
        }
        return true
      }
      false
    } else {
      if (!world.isRemote)
        onBlockActivatedReal(world, x, y, z, player, side, xOffs, yOffs, zOffs)
      else
        hasBlockGui
    }
  }
}
