/*
 * Copyright (c) bdew, 2014 - 2015
 * https://github.com/bdew/ae2stuff
 *
 * This mod is distributed under the terms of the Minecraft Mod Public
 * License 1.0, or MMPL. Please check the contents of the license located in
 * http://bdew.net/minecraft-mod-public-license/
 */

package net.bdew.ae2stuff.machines.encoder

import appeng.api.config.FuzzyMode
import appeng.api.networking.events.{MENetworkEventSubscribe, MENetworkPowerStatusChange}
import appeng.api.networking.storage.IStorageGrid
import appeng.api.storage.data.IAEItemStack
import appeng.util.item.AEItemStack
import net.bdew.ae2stuff.AE2Defs
import net.bdew.ae2stuff.grid.GridTile
import net.bdew.lib.block.TileKeepData
import net.bdew.lib.nbt.NBT
import net.bdew.lib.rotate.RotatableTile
import net.bdew.lib.tile.TileExtended
import net.bdew.lib.tile.inventory.{PersistentInventoryTile, SidedInventory}
import net.minecraft.block.Block
import net.minecraft.item.ItemStack
import net.minecraft.nbt.NBTTagCompound
import net.minecraft.world.World
import net.minecraftforge.common.util.ForgeDirection
import net.minecraftforge.oredict.OreDictionary

class TileEncoder extends TileExtended with GridTile with PersistentInventoryTile with SidedInventory with RotatableTile with TileKeepData {
  override def getSizeInventory = 12

  object slots {
    val recipe = (0 until 9).toArray
    val result = 9
    val patterns = 10
    val encoded = 11
  }

  lazy val blankPattern = AE2Defs.materials.blankPattern()
  lazy val encodedPattern = AE2Defs.items.encodedPattern().maybeItem().orNull()

  def getRecipe = slots.recipe map getStackInSlot

  def getResult = getStackInSlot(slots.result)

  override def markDirty() {
    if (worldObj != null && !worldObj.isRemote)
      inv(slots.encoded) = encodePattern() // direct to prevent an infinite recursion
    super.markDirty()
  }

  def encodePattern(): ItemStack = {
    val res = getResult
    if (encodedPattern == null || res == null || res.getItem == null || res.stackSize <= 0 || !getRecipe.exists(_ != null) || getStackInSlot(slots.patterns) == null)
      return null

    val newStack = new ItemStack(encodedPattern)

    newStack.setTagCompound(
      NBT(
        "in" -> getRecipe.map(x =>
          if (x == null)
            new NBTTagCompound
          else
            NBT.from(x.writeToNBT _)
        ).toList,
        "out" -> List(getResult),
        "crafting" -> true
      )
    )

    newStack
  }

  private def sanitizeWildcard(stack: ItemStack): ItemStack = {
    val copy = stack.copy()
    copy.stackSize = 1
    if (copy.getItemDamage == OreDictionary.WILDCARD_VALUE)
      copy.setItemDamage(0)
    copy
  }

  def findMatchingRecipeStack(stacks: Iterable[ItemStack]): ItemStack = {
    import scala.collection.JavaConversions._

    val validStacks = stacks.filter(s => s != null && s.getItem != null)
    if (validStacks.isEmpty) return null

    val grid = if (node != null) node.getGrid else null
    if (grid != null) {
      val storageGrid = grid.getCache[IStorageGrid](classOf[IStorageGrid])
      if (storageGrid != null && storageGrid.getItemInventory != null) {
        val storage = storageGrid.getItemInventory.getStorageList
        var craftableFallback: IAEItemStack = null
        for (stack <- validStacks) {
          val matches: Iterable[IAEItemStack] =
            if (stack.getItemDamage == OreDictionary.WILDCARD_VALUE) {
              val probe = sanitizeWildcard(stack)
              Option(AEItemStack.create(probe))
                .map(ae => storage.findFuzzy(ae, FuzzyMode.IGNORE_ALL).toIterable)
                .getOrElse(Iterable.empty)
            } else {
              Option(AEItemStack.create(stack))
                .flatMap(ae => Option(storage.findPrecise(ae)))
                .toIterable
            }

          for (found <- matches if found != null) {
            if (found.getStackSize > 0) {
              val copy = found.getItemStack.copy()
              copy.stackSize = 1
              return copy
            } else if (craftableFallback == null) {
              craftableFallback = found
            }
          }
        }
        if (craftableFallback != null) {
          val copy = craftableFallback.getItemStack.copy()
          copy.stackSize = 1
          return copy
        }
      }
    }

    // Fallback to the first variant (with WILDCARD_VALUE normalized to 0)
    sanitizeWildcard(validStacks.head)
  }

  override def afterTileBreakSave(t: NBTTagCompound): NBTTagCompound = {
    t.removeTag("ae_node")
    // Ориентация ("rotation") сохраняется в предмете — как в upstream bdew:
    // перемещённый энкодер ставится с прежним направлением.
    t
  }

  override def beforeTileBreakLoad(t: NBTTagCompound): NBTTagCompound = {
    // Предметы, сохранённые версиями <= 0.5.1.39, не содержат "rotation"
    // (ранняя версия аудита вырезала тег): bdlib DataSlotDirection.load на
    // отсутствующем ключе читает getByte = 0 = ForgeDirection.DOWN, поэтому
    // подставляем дефолт UP до загрузки
    if (!t.hasKey("rotation")) t.setByte("rotation", ForgeDirection.UP.ordinal().toByte)
    t
  }

  // Inventory stuff

  allowSided = true
  override def canExtractItem(slot: Int, stack: ItemStack, side: Int) = false
  override def getAccessibleSlotsFromSide(side: Int) = Array(slots.patterns)
  override def isItemValidForSlot(slot: Int, stack: ItemStack) =
    slot == slots.patterns && stack != null && blankPattern.isSameAs(stack)

  override def getMachineRepresentation = new ItemStack(BlockEncoder)
  override def getIdlePowerUsage = MachineEncoder.idlePowerDraw

  @MENetworkEventSubscribe
  def networkPowerStatusChange(ev: MENetworkPowerStatusChange): Unit = {
    if (node != null && worldObj != null && !worldObj.isRemote && worldObj.blockExists(xCoord, yCoord, zCoord)) {
      val newMeta = if (node.isActive) 1 else 0
      if (newMeta != worldObj.getBlockMetadata(xCoord, yCoord, zCoord)) {
        worldObj.setBlockMetadataWithNotify(xCoord, yCoord, zCoord, newMeta, 3)
      }
    }
  }

  override def shouldRefresh(oldBlock: Block, newBlock: Block, oldMeta: Int, newMeta: Int, world: World, x: Int, y: Int, z: Int) = oldBlock != newBlock
}
