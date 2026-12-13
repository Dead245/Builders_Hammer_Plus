package buildershammer.Interactions;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

import com.hypixel.hytale.codec.builder.BuilderCodec;
import com.hypixel.hytale.component.CommandBuffer;
import com.hypixel.hytale.component.ComponentAccessor;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.logger.HytaleLogger;
import com.hypixel.hytale.math.util.ChunkUtil;
import com.hypixel.hytale.protocol.BlockSoundEvent;
import com.hypixel.hytale.protocol.InteractionState;
import com.hypixel.hytale.protocol.InteractionSyncData;
import com.hypixel.hytale.protocol.InteractionType;
import com.hypixel.hytale.server.core.asset.type.blocksound.config.BlockSoundSet;
import com.hypixel.hytale.server.core.asset.type.blocktype.config.BlockType;
import com.hypixel.hytale.server.core.asset.type.blocktype.config.StateData;
import com.hypixel.hytale.server.core.asset.type.gameplay.GameplayConfig;
import com.hypixel.hytale.server.core.asset.type.gameplay.WorldConfig;
import com.hypixel.hytale.server.core.entity.InteractionContext;
import com.hypixel.hytale.server.core.entity.entities.Player;
import com.hypixel.hytale.server.core.inventory.ItemStack;
import com.hypixel.hytale.server.core.modules.interaction.interaction.CooldownHandler;
import com.hypixel.hytale.server.core.modules.interaction.interaction.config.client.SimpleBlockInteraction;
import com.hypixel.hytale.server.core.universe.world.SoundUtil;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.chunk.BlockChunk;
import com.hypixel.hytale.server.core.universe.world.chunk.BlockOperations;
import com.hypixel.hytale.server.core.universe.world.chunk.WorldChunk;
import com.hypixel.hytale.server.core.universe.world.chunk.section.BlockSection;
import com.hypixel.hytale.server.core.universe.world.storage.ChunkGrid;
import com.hypixel.hytale.server.core.universe.world.storage.ChunkStore;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;

import org.joml.Vector3i;


import buildershammer.BuildersHammer;

public class HammerChangeState extends SimpleBlockInteraction {
    
    //Used as one part to register the interaction
    public static final BuilderCodec<HammerChangeState> CODEC = BuilderCodec.builder(
            HammerChangeState.class, HammerChangeState::new, SimpleBlockInteraction.CODEC)
            .documentation("Cycles the selected block through all available states. (Builders Hammer+)")
            .build();

    @Override
    protected void interactWithBlock(@Nonnull World world, @Nonnull CommandBuffer<EntityStore> cmdBuffer,
        @Nonnull InteractionType intType, @Nonnull InteractionContext intCxt, @Nullable ItemStack itmStk,
        @Nonnull ChunkGrid chunkGrid, @Nonnull Vector3i blockPos, @Nonnull CooldownHandler cooldownHndlr) {
        //BuilderChangeState Interaction
        Ref<EntityStore> userRef = intCxt.getEntity();
        Player playerComponent = cmdBuffer.getComponent(userRef, Player.getComponentType());

        InteractionSyncData interactionState = intCxt.getState();
        interactionState.state = InteractionState.NotFinished;

        if (playerComponent == null) {
        (HytaleLogger.getLogger().at(Level.INFO)
         .atMostEvery(5, TimeUnit.MINUTES)).log("HammerChangeState requires a Player but was used for: %s", userRef);
         return;
        } // Maybe remove this requirement

        int stateDirection = 0;
        switch (intType) {
          case InteractionType.Primary -> {
                // Cycle Forwards
                stateDirection = 1;
          }
          case InteractionType.Secondary -> {
                // Cycle Backwards
                stateDirection = -1;
          }
          default -> {
                // Cycle forwards if not Primary/Secondary
                stateDirection = 1;
          }
        }

        final ChunkStore chkStore = world.getChunkStore();
        final Store<ChunkStore> chkStoreStore = chkStore.getStore();

        long chunkIndex = ChunkUtil.indexChunkFromBlock(blockPos.x, blockPos.z);
        Ref<ChunkStore> chunkReference = chkStore.getChunkReference(chunkIndex);
        if (chunkReference == null || !chunkReference.isValid()) {
            interactionState.state = InteractionState.Failed;
            return;
        }

        final WorldChunk worldChunkComponent = chkStoreStore.getComponent(chunkReference, WorldChunk.getComponentType());
        assert worldChunkComponent != null;
        
        final BlockChunk blockChunkComponent = chkStoreStore.getComponent(chunkReference, BlockChunk.getComponentType());
        assert blockChunkComponent != null;

        final var sectionRef = chkStore.getChunkSectionReferenceAtBlock(blockPos.x, blockPos.y, blockPos.z);
        if (sectionRef == null || !sectionRef.isValid()) return;

        final var blockSection = chkStoreStore.getComponent(sectionRef, BlockSection.getComponentType());
        assert blockSection != null;

        int blockID = blockSection.get(blockPos.x, blockPos.y, blockPos.z);
        BlockType blockType = BlockType.getAssetMap().getAsset(blockID);
        
        //Make sure player can change/edit blocks first
        GameplayConfig gameplayConfig = world.getGameplayConfig();
        WorldConfig worldConfig = gameplayConfig.getWorldConfig();

        boolean blockBreakingAllowed = worldConfig.isBlockBreakingAllowed(blockType);
        if (!blockBreakingAllowed) {
            interactionState.state = InteractionState.Failed;
            return;
        }

        String stringID = blockType.getId();

        //Get config values
        BuildersHammer bHammer = BuildersHammer.getInstance();
        boolean permission = bHammer.canEdit(stringID, playerComponent.getGameMode().name(), "State");
        if(!permission) {
            interactionState.state = InteractionState.Failed;
            return;
        }

        StateData stData = blockType.getState();
        if (stData == null) {
            interactionState.state = InteractionState.Failed;
            return;
        }

        //I guess this is the proper way to get the states?
        Map<String, Integer> packetData = stData.toPacket(blockType);

        List<String> states = new ArrayList<>(packetData.keySet());
        states.add(0,"default");

        String currState = blockType.getStateForBlock(blockType); //current state
        int stateIndex = states.indexOf(currState);
        if (stateIndex == -1) stateIndex = 0;

        stateIndex = Math.floorMod(stateIndex + stateDirection, states.size());

        Ref<ChunkStore> sectionReference = chkStore.getChunkSectionReferenceAtBlock(blockPos.x, blockPos.y, blockPos.z);
        if (sectionReference == null) {
            interactionState.state = InteractionState.Failed;
            return;
        }
        BlockOperations.setBlockInteractionState(chkStore, sectionReference, blockPos.x, blockPos.y, blockPos.z, blockType, states.get(stateIndex), permission);
        interactionState.state = InteractionState.Finished;

        //Add sound when editing the block, pulled from CycleBlockGroup interaction
        BlockSoundSet soundSet = BlockSoundSet.getAssetMap().getAsset(blockType.getBlockSoundSetIndex());    
        if (soundSet != null) {
            int soundEventIndex = soundSet.getSoundEventIndices().getOrDefault(BlockSoundEvent.Hit, 0);
            if (soundEventIndex != 0) {
                SoundUtil.playSoundEvent3d(userRef, soundEventIndex, blockPos.x + 0.5D, blockPos.y + 0.5D, blockPos.z + 0.5D, (ComponentAccessor)cmdBuffer);
            }
        } 
    }

    @Override
    protected void simulateInteractWithBlock(@Nonnull InteractionType arg0, @Nonnull InteractionContext arg1,
            @Nullable ItemStack arg2, @Nonnull World arg3, @Nonnull ChunkGrid arg4, @Nonnull Vector3i arg5) {
        // TODO Auto-generated method stub
        throw new UnsupportedOperationException("Unimplemented method 'simulateInteractWithBlock'");
    }
    
}
