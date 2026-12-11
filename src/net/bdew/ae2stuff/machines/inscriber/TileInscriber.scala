/*
 * Copyright (c) bdew, 2014 - 2015
 * https://github.com/bdew/ae2stuff
 *
 * This mod is distributed under the terms of the Minecraft Mod Public
 * License 1.0, or MMPL. Please check the contents of the license located in
 * http://bdew.net/minecraft-mod-public-license/
 */

package net.bdew.ae2stuff.machines.inscriber

import appeng.api.AEApi
import appeng.api.config.Upgrades
import appeng.api.features.{IInscriberRecipe, InscriberProcessType}
import appeng.api.networking.GridNotification
import com.google.common.base.Optional
import net.bdew.ae2stuff.AE2Defs
import net.bdew.ae2stuff.grid.{GridTile, PoweredTile}
import net.bdew.ae2stuff.misc.UpgradeInventory
import net.bdew.lib.block.TileKeepData
import net.bdew.lib.data.base.{TileDataSlots, UpdateKind}
import net.bdew.lib.data.{DataSlotBoolean, DataSlotFloat, DataSlotItemStack}
import net.bdew.lib.items.ItemUtils
import net.bdew.lib.tile.inventory.{PersistentInventoryTile, SidedInventory}
import net.minecraft.block.Block
import net.minecraft.item.ItemStack
import net.minecraft.nbt.NBTTagCompound
import net.minecraft.world.World
import net.minecraftforge.oredict.OreDictionary

class TileInscriber extends TileDataSlots with GridTile with SidedInventory with PersistentInventoryTile with PoweredTile with TileKeepData {
  override def getSizeInventory = 4
  override def getMachineRepresentation = new ItemStack(BlockInscriber)
  override def powerCapacity = MachineInscriber.powerCapacity
  override def getIdlePowerUsage = MachineInscriber.idlePowerDraw

  object slots {
    val top = 0
    val middle = 1
    val bottom = 2
    val output = 3
  }

  lazy val namePress = AE2Defs.materials.namePress()

  val upgrades = new UpgradeInventory("upgrades", this, 5, Set(Upgrades.SPEED))
  val progress = DataSlotFloat("progress", this).setUpdate(UpdateKind.SAVE, UpdateKind.GUI)
  val output = DataSlotItemStack("output", this).setUpdate(UpdateKind.SAVE)

  val topLocked = DataSlotBoolean("topLocked", this, true).setUpdate(UpdateKind.SAVE, UpdateKind.GUI)
  val bottomLocked = DataSlotBoolean("bottomLocked", this, true).setUpdate(UpdateKind.SAVE, UpdateKind.GUI)

  persistLoad.listen(tag => {
    // This forces the values to be true when loading from older versions
    if (!tag.hasKey("topLocked")) topLocked := true
    if (!tag.hasKey("bottomLocked")) bottomLocked := true
  })

  def isWorking = output :!= null

  private def syncActivityMeta(active: Boolean): Unit = {
    if (worldObj != null && !worldObj.isRemote && worldObj.blockExists(xCoord, yCoord, zCoord)) {
      val targetMeta = if (active) 1 else 0
      if (worldObj.getBlockMetadata(xCoord, yCoord, zCoord) != targetMeta)
        worldObj.setBlockMetadataWithNotify(xCoord, yCoord, zCoord, targetMeta, 3)
    }
  }

  serverTick.listen(() => {
    if (isAwake) {
      if (!isWorking) {
        // No progress going - try starting Name Press rename first, then standard Inscriber recipes
        findNamePressOutput match {
          case Some(renamed) =>
            output := renamed
            progress := 0
            decrStackSize(slots.middle, 1)
          case None =>
            findFinalRecipe foreach { recipe =>
              if (recipe.getOutput != null) {
                output := recipe.getOutput.copy()
                progress := 0
                decrStackSize(slots.middle, 1)
                if (recipe.getProcessType == InscriberProcessType.Press) {
                  if (getStackInSlot(slots.top) != null) decrStackSize(slots.top, 1)
                  if (getStackInSlot(slots.bottom) != null) decrStackSize(slots.bottom, 1)
                }
              }
            }
        }
        if (!isWorking) // Failed - go sleep
          sleep()
      }
      if (isWorking) {
        // Have something to do
        if (progress < 1F) {
          // Not finished - try progressing
          val ticks = math.max(1, MachineInscriber.cycleTicks)
          val progressPerTick = (1F / ticks) * (1 + upgrades.cards(Upgrades.SPEED))
          val powerNeeded = MachineInscriber.cyclePower * progressPerTick
          if (powerStored >= powerNeeded) {
            // Have enough power - consume it and add to progress.
            // Кламп к 1.0: с картами скорости перескок через единицу даёт fill>1
            // в прогресс-баре (UV за пределами текстуры атласа).
            progress := math.min(1F, progress.value + progressPerTick)
            powerStored -= powerNeeded
          } else {
            // Not enough power - sleep
            sleep()
          }
        }
        if (progress >= 1F) {
          // Finished - try to output
          val outCopy = output.value
          val oStack = getStackInSlot(slots.output)
          if (outCopy != null && (oStack == null || (ItemUtils.isSameItem(oStack, outCopy) && oStack.stackSize + outCopy.stackSize <= math.min(oStack.getMaxStackSize, getInventoryStackLimit)))) {
            // Can output - finish process
            if (oStack == null) {
              setInventorySlotContents(slots.output, outCopy.copy())
            } else {
              oStack.stackSize += outCopy.stackSize
              markDirty()
            }
            output := null
            progress := 0
          } else {
            // Can't output - switch to sleep mode
            sleep()
          }
        }
        requestPowerIfNeeded()
      }
      syncActivityMeta(isAwake)
    }
  })

  override def afterTileBreakSave(t: NBTTagCompound): NBTTagCompound = {
    t.removeTag("ae_node")
    t
  }

  override def onGridNotification(p1: GridNotification): Unit = {
    wakeup()
  }

  override def markDirty(): Unit = {
    wakeup()
    super.markDirty()
  }

  allowSided = true

  import scala.collection.JavaConversions._

  private def isNamePress(s: ItemStack): Boolean = s != null && namePress.isSameAs(s)

  private def areTagsEqual(a: ItemStack, b: ItemStack): Boolean = {
    val ta = a.getTagCompound
    val tb = b.getTagCompound
    val emptyA = ta == null || ta.hasNoTags
    val emptyB = tb == null || tb.hasNoTags
    if (emptyA && emptyB) true
    else if (emptyA != emptyB) false
    else ta.equals(tb)
  }

  private def isSameRecipeStack(recStack: ItemStack, slotStack: ItemStack): Boolean = {
    if (recStack == null || slotStack == null) return recStack == slotStack
    if (recStack.getItem != slotStack.getItem) return false
    if (recStack.getItemDamage != OreDictionary.WILDCARD_VALUE &&
      slotStack.getItemDamage != OreDictionary.WILDCARD_VALUE &&
      recStack.getItemDamage != slotStack.getItemDamage)
      return false
    areTagsEqual(recStack, slotStack)
  }

  def findNamePressOutput: Option[ItemStack] = {
    val top = getStackInSlot(slots.top)
    val middle = getStackInSlot(slots.middle)
    val bottom = getStackInSlot(slots.bottom)
    val isTopNP = isNamePress(top)
    val isBotNP = isNamePress(bottom)
    if (middle != null && (isTopNP || isBotNP) && (isTopNP || top == null) && (isBotNP || bottom == null)) {
      val sb = new StringBuilder
      if (isTopNP && top.hasTagCompound)
        sb.append(top.getTagCompound.getString("InscribeName"))
      if (isBotNP && bottom.hasTagCompound) {
        val sub = bottom.getTagCompound.getString("InscribeName")
        if (sb.nonEmpty && sub.nonEmpty) sb.append(" ")
        sb.append(sub)
      }
      val newName = sb.toString()
      if (newName.isEmpty) {
        if (!middle.hasDisplayName) return None
        val res = middle.copy()
        res.stackSize = 1
        res.func_135074_t() // Clear custom display name
        if (res.getTagCompound != null && res.getTagCompound.hasNoTags)
          res.setTagCompound(null)
        Some(res)
      } else {
        if (middle.hasDisplayName && middle.getDisplayName == newName) return None
        val res = middle.copy()
        res.stackSize = 1
        res.setStackDisplayName(newName)
        Some(res)
      }
    } else None
  }

  def findFinalRecipe: Option[IInscriberRecipe] =
    AEApi.instance().registries().inscriber().getRecipes find isMatchingFullRecipe

  // Сторонние реализации IInscriberRecipe могут нарушить контракт:
  // вернуть null из getTopOptional/getBottomOptional или getInputs —
  // нормализуем, чтобы чужой баг не уронил тик сервера.
  private def safeOptional(o: Optional[ItemStack]): Optional[ItemStack] =
    if (o == null) Optional.absent() else o

  private def recipeInputs(rec: IInscriberRecipe): Seq[ItemStack] =
    if (rec.getInputs == null) Seq.empty else rec.getInputs.toSeq

  def isMatchingFullRecipe(rec: IInscriberRecipe): Boolean = {
    val top = getStackInSlot(slots.top)
    val middle = getStackInSlot(slots.middle)
    val bottom = getStackInSlot(slots.bottom)
    if (middle == null) return false
    val recTop = safeOptional(rec.getTopOptional).orNull()
    val recBottom = safeOptional(rec.getBottomOptional).orNull()
    val platesMatch =
      (isSameRecipeStack(recTop, top) && isSameRecipeStack(recBottom, bottom)) ||
        (isSameRecipeStack(recTop, bottom) && isSameRecipeStack(recBottom, top))
    platesMatch && recipeInputs(rec).exists(rs => isSameRecipeStack(rs, middle))
  }

  private def matchesPartialSide(recPlate: Optional[ItemStack], slotOpt: Option[ItemStack]): Boolean =
    slotOpt.forall(s => recPlate.isPresent && isSameRecipeStack(recPlate.get(), s))

  def isMatchingPartialRecipe(rec: IInscriberRecipe, top: Option[ItemStack], middle: Option[ItemStack], bottom: Option[ItemStack]): Boolean = {
    if (middle.exists(m => !recipeInputs(rec).exists(rs => isSameRecipeStack(rs, m))))
      return false
    (matchesPartialSide(safeOptional(rec.getTopOptional), top) && matchesPartialSide(safeOptional(rec.getBottomOptional), bottom)) ||
      (matchesPartialSide(safeOptional(rec.getTopOptional), bottom) && matchesPartialSide(safeOptional(rec.getBottomOptional), top))
  }

  def isValidPartialRecipe(top: Option[ItemStack], middle: Option[ItemStack], bottom: Option[ItemStack]): Boolean = {
    val isNamePressCombo = (top.exists(isNamePress) || bottom.exists(isNamePress)) && top.forall(isNamePress) && bottom.forall(isNamePress)
    isNamePressCombo || AEApi.instance().registries().inscriber().getRecipes.exists(rec => isMatchingPartialRecipe(rec, top, middle, bottom))
  }

  override def isItemValidForSlot(slot: Int, stack: ItemStack) =
    stack != null && stack.getItem != null && (slot match {
      case slots.top => isValidPartialRecipe(Some(stack), Option(inv(slots.middle)), Option(inv(slots.bottom)))
      case slots.middle => isValidPartialRecipe(Option(inv(slots.top)), Some(stack), Option(inv(slots.bottom)))
      case slots.bottom => isValidPartialRecipe(Option(inv(slots.top)), Option(inv(slots.middle)), Some(stack))
      case _ => false
    })

  override def canExtractItem(slot: Int, stack: ItemStack, side: Int) = slot match {
    case slots.output => true
    case slots.top => (!topLocked) && (output :== null) && inv(slots.middle) == null
    case slots.bottom => (!bottomLocked) && (output :== null) && inv(slots.middle) == null
    case _ => false
  }

  override def shouldRefresh(oldBlock: Block, newBlock: Block, oldMeta: Int, newMeta: Int, world: World, x: Int, y: Int, z: Int) = oldBlock != newBlock
}
