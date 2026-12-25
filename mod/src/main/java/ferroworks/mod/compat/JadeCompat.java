package ferroworks.mod.compat;

import com.mojang.serialization.MapCodec;
import ferroworks.core.Factory;
import ferroworks.core.Stack;
import ferroworks.core.node.Node;
import ferroworks.mod.FactoryLevel;
import ferroworks.mod.Ferroworks;
import ferroworks.mod.Readout;
import ferroworks.mod.block.DepositBlock;
import ferroworks.mod.block.MachineBlock;
import ferroworks.mod.block.OilSeepBlock;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import snownee.jade.api.BlockAccessor;
import snownee.jade.api.IBlockComponentProvider;
import snownee.jade.api.IServerDataProvider;
import snownee.jade.api.ITooltip;
import snownee.jade.api.IWailaClientRegistration;
import snownee.jade.api.IWailaCommonRegistration;
import snownee.jade.api.IWailaPlugin;
import snownee.jade.api.WailaPlugin;
import snownee.jade.api.config.IPluginConfig;

import java.util.List;

/** Shows how a machine is doing, and how much ore is left, in the box that Jade draws for the block under the crosshair. */
@WailaPlugin
public final class JadeCompat implements IWailaPlugin {
    private static final Lines MACHINE = new Lines("machine"), DEPOSIT = new Lines("deposit");

    @Override
    public void register(IWailaCommonRegistration r) {
        r.registerBlockDataProvider(MACHINE, MachineBlock.class);
        r.registerBlockDataProvider(DEPOSIT, DepositBlock.class);
        r.registerBlockDataProvider(DEPOSIT, OilSeepBlock.class);
    }

    @Override
    public void registerClient(IWailaClientRegistration r) {
        r.registerBlockComponent(MACHINE, MachineBlock.class);
        r.registerBlockComponent(DEPOSIT, DepositBlock.class);
        r.registerBlockComponent(DEPOSIT, OilSeepBlock.class);
    }

    /** The server writes the lines, because only it knows the whole factory. */
    private static final class Lines implements IServerDataProvider<BlockAccessor>, IBlockComponentProvider {
        private final ResourceLocation id;
        private final MapCodec<List<Component>> codec;

        Lines(String name) {
            id = Ferroworks.id(name);
            codec = ComponentSerialization.CODEC.listOf().fieldOf(id.toString());
        }

        @Override
        public ResourceLocation getUid() {
            return id;
        }

        @Override
        public void appendServerData(CompoundTag data, BlockAccessor at) {
            if (!(at.getLevel() instanceof ServerLevel level)) return;
            Factory f = FactoryLevel.get(level).factory;
            long pos = at.getPosition().asLong();
            Block block = at.getBlock();
            if (block instanceof MachineBlock) {
                Node n = f.whole(f.at(pos));
                if (n != null) at.writeData(codec, Readout.lines(level, n));
            } else {
                Stack s = f.deposits.at(pos);
                if (s != null) at.writeData(codec, List.of(Readout.deposit(f, s)));
            }
        }

        @Override
        public void appendTooltip(ITooltip tooltip, BlockAccessor at, IPluginConfig config) {
            at.readData(codec).ifPresent(tooltip::addAll);
        }
    }
}
