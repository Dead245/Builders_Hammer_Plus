package buildershammer.Interactions;

import javax.annotation.Nonnull;

import com.hypixel.hytale.codec.KeyedCodec;
import com.hypixel.hytale.codec.builder.BuilderCodec;
import com.hypixel.hytale.protocol.InteractionState;
import com.hypixel.hytale.protocol.InteractionType;
import com.hypixel.hytale.server.core.entity.InteractionContext;
import com.hypixel.hytale.server.core.modules.interaction.interaction.CooldownHandler;
import com.hypixel.hytale.server.core.modules.interaction.interaction.config.SimpleInstantInteraction;

/*
In Hytale 0.8.1 you cannot filter an interaction to only work on certain items easily, this interaction is used to filter the builders hammer interaction to only work on the hammers.
This interaction isn't restricted to the builders hammer, it can be used to filter any interaction to only work on certain items. The item IDs are specified in the interaction config.
*/

public class ItemFilter extends SimpleInstantInteraction {
    //Used as one part to register the interaction
    public static final BuilderCodec<ItemFilter> CODEC = BuilderCodec.builder(
            ItemFilter.class, ItemFilter::new, SimpleInstantInteraction.CODEC)
            .documentation("Adds item filtering capability to interactions. Put what interaction should trigger in the 'Next' section. Leave the list blank to check for no item held. (Builders Hammer+)")
            .append(new KeyedCodec<>("Item IDs", BuilderCodec.STRING_ARRAY), 
            (config, value) -> config.itemFilter = value,
            config -> config.itemFilter).add()
            .documentation("List of item IDs to check for.")
            .build();

    String[] itemFilter;

    @Override
    protected void firstRun(@Nonnull InteractionType intType, @Nonnull InteractionContext intCxt,
            @Nonnull CooldownHandler cooldownHndlr) {
        if (intCxt.getHeldItem() == null) {
            if (itemFilter.length == 0) {
                intCxt.getState().state = InteractionState.Finished;
            } else {
                intCxt.getState().state = InteractionState.Failed;
            }
            return;
        }

        String heldItemId = intCxt.getHeldItem().getItemId();
        
        boolean validItem = false;
        for (String itemId : itemFilter) {
            if (itemId.equals(heldItemId)) {
                validItem = true;
                break;
            }
        }

        if (!validItem) {
            intCxt.getState().state = InteractionState.Failed;
        } else {
            intCxt.getState().state = InteractionState.Finished;
        }
    }

}
