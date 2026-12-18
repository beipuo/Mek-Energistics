package com.beipuo.mekenergistics.crafting;

import com.beipuo.mekenergistics.blockentity.support.MePatternSlotTransfer;
import com.beipuo.mekenergistics.item.MeTierInstallerItem;
import com.beipuo.mekenergistics.registry.ModRecipeSerializers;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.ShapelessRecipe;

/**
 * Turns a machine item into its ME variant with an ME Factory Installer. A plain shapeless recipe
 * would delete the contents, energy, upgrades and settings stored in the machine item.
 */
public final class MeInstallationRecipe extends ShapelessRecipe {
    public MeInstallationRecipe(ShapelessRecipe recipe) {
        super(recipe.getGroup(), recipe.category(), recipe.getResultItem(RegistryAccess.EMPTY), recipe.getIngredients());
    }

    @Override
    public ItemStack assemble(CraftingInput input, HolderLookup.Provider registries) {
        ItemStack result = super.assemble(input, registries);
        for (ItemStack stack : input.items()) {
            if (!stack.isEmpty() && !(stack.getItem() instanceof MeTierInstallerItem)) {
                MePatternSlotTransfer.copyMachineItemData(stack, result);
            }
        }
        return result;
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return ModRecipeSerializers.MACHINE_INSTALLATION.get();
    }

    public static final class Serializer implements RecipeSerializer<MeInstallationRecipe> {
        private static final MapCodec<MeInstallationRecipe> CODEC =
                RecipeSerializer.SHAPELESS_RECIPE.codec().xmap(MeInstallationRecipe::new, recipe -> recipe);
        private static final StreamCodec<RegistryFriendlyByteBuf, MeInstallationRecipe> STREAM_CODEC =
                RecipeSerializer.SHAPELESS_RECIPE.streamCodec().map(MeInstallationRecipe::new, recipe -> recipe);

        @Override
        public MapCodec<MeInstallationRecipe> codec() {
            return CODEC;
        }

        @Override
        public StreamCodec<RegistryFriendlyByteBuf, MeInstallationRecipe> streamCodec() {
            return STREAM_CODEC;
        }
    }
}
