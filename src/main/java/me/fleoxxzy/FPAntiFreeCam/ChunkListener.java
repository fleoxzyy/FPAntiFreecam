package me.fleoxxzy.FPAntiFreeCam;

import com.github.retrooper.packetevents.event.PacketListener;
import com.github.retrooper.packetevents.event.PacketReceiveEvent;
import com.github.retrooper.packetevents.event.PacketSendEvent;
import com.github.retrooper.packetevents.protocol.packettype.PacketType;
import com.github.retrooper.packetevents.protocol.player.User;
import com.github.retrooper.packetevents.protocol.world.chunk.BaseChunk;
import com.github.retrooper.packetevents.protocol.world.chunk.Column;
import com.github.retrooper.packetevents.protocol.world.chunk.LightData;
import com.github.retrooper.packetevents.protocol.world.chunk.TileEntity;
import com.github.retrooper.packetevents.protocol.world.chunk.impl.v_1_18.Chunk_v1_18;
import com.github.retrooper.packetevents.protocol.world.chunk.palette.DataPalette;
import com.github.retrooper.packetevents.protocol.world.chunk.palette.GlobalPalette;
import com.github.retrooper.packetevents.protocol.world.chunk.palette.ListPalette;
import com.github.retrooper.packetevents.protocol.world.chunk.palette.MapPalette;
import com.github.retrooper.packetevents.protocol.world.chunk.palette.Palette;
import com.github.retrooper.packetevents.protocol.world.chunk.palette.PaletteType;
import com.github.retrooper.packetevents.protocol.world.chunk.palette.SingletonPalette;
import com.github.retrooper.packetevents.protocol.world.chunk.storage.BaseStorage;
import com.github.retrooper.packetevents.protocol.world.chunk.storage.BitStorage;
import com.github.retrooper.packetevents.protocol.world.states.WrappedBlockState;
import com.github.retrooper.packetevents.util.Vector3i;
import com.github.retrooper.packetevents.protocol.entity.type.EntityType;
import com.github.retrooper.packetevents.protocol.entity.type.EntityTypes;
import com.github.retrooper.packetevents.protocol.player.UserProfile;
import com.github.retrooper.packetevents.util.Vector3d;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityAnimation;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityEffect;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityEquipment;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityHeadLook;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityMetadata;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityRotation;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityStatus;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityVelocity;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerPlayerInfo;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerPlayerInfoRemove;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerRemoveEntityEffect;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerSetPassengers;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerSpawnPlayer;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerUpdateAttributes;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerBlockAction;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerBlockChange;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerBlockEntityData;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerChunkData;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerDestroyEntities;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEffect;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityPositionSync;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityRelativeMove;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityRelativeMoveAndRotation;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntitySoundEffect;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityTeleport;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerMultiBlockChange;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerParticle;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerSoundEffect;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerSpawnEntity;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerUnloadChunk;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerUpdateLight;
import org.bukkit.Bukkit;
import io.github.retrooper.packetevents.util.SpigotConversionUtil;
import org.bukkit.World;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.BitSet;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * PacketEvents listener that intercepts outbound chunk/block-change packets
 * and replaces hidden underground blocks with air for eligible players.
 *
 * Supports:
 *  - CHUNK_DATA          (initial chunk load and full re-send)
 *  - BLOCK_CHANGE        (single block update)
 *  - MULTI_BLOCK_CHANGE  (section batch update)
 *  - BLOCK_ENTITY_DATA   tile entity updates sent after the chunk
 *  - BLOCK_ACTION        chest/door/furnace animations at hidden positions
 *  - EFFECT              block break/smoke particles at hidden positions
 *  - SOUND_EFFECT        positional sounds (doors, chests, redstone)
 *  - ENTITY_SOUND_EFFECT sounds attached to hidden underground entities
 *  - PARTICLE              particles at hidden positions (redstone dust, smoke, etc.)
 *  - SPAWN_ENTITY          entity spawns below voidY (pie-chart / ESP leak fix)
 *
 * IMPROVEMENTS in this version:
 *  1. BLOCK_ENTITY_DATA packets are now cancelled when the block entity's
 *     position is at or below voidY. Without this, a packet-sniffing FreeCam
 *     client could still receive chest/furnace/hopper NBT data even though
 *     the block was visually replaced with air — leaking base contents.
 *
 *  2. Tile entities embedded in CHUNK_DATA are now stripped from the column's
 *     tileEntities array for positions at or below voidY. Same data-leak fix
 *     as above but for the initial chunk send.
 *
 *  3. Per-world voidY: all packet handlers now call plugin.getVoidY(worldName)
 *     instead of the global plugin.getVoidY(), so different worlds can have
 *     different underground floor depths.
 */
public final class ChunkListener implements PacketListener {

    private final FPAntiFreeCam plugin;
    private final SmartFillEngine smartFill;

    /**
     * Thread-safe cache of entity ID → last-known Y coordinate.
     * Populated from SPAWN_ENTITY packets (which carry the entity's position)
     * so that ENTITY_SOUND_EFFECT can look up the Y without touching Bukkit API.
     * This avoids the Folia AsyncCatcher crash caused by calling
     * world.getEntities() on the Netty IO thread.
     */
    private final Map<Integer, int[]> entityYCache = new ConcurrentHashMap<>();

    /**
     * Per-player record of which chunk sections were actually sent with
     * Smart Fill blocks in them, keyed by {@code (cx << 32) | (cz & 0xFFFFFFFFL)}.
     *
     * BUGFIX (Bedrock): Geyser turns every chunk re-send into a full chunk
     * rebuild on the Bedrock client, which shows as a visible reload. The
     * Smart Fill refresh tasks used to re-send chunks that had nothing masked
     * in them at all (open sky, oceans, solid rock), so Bedrock players saw
     * chunks reloading every second or two. Refreshes are now limited to
     * chunks this map says the client still has fake blocks in.
     */
    private final Map<UUID, Map<Long, MaskedChunk>> maskedChunks = new ConcurrentHashMap<>();

    /**
     * Per-player chunks the client was sent with flat (non-Smart-Fill)
     * masking in them, keyed like {@link #maskedChunks}.
     *
     * BUGFIX (void gaps underground): flat masking relied on ONE full view
     * refresh when protection turned off to replace every masked chunk. If
     * that refresh was skipped (refresh cooldowns, a teleport, a quick
     * on/off flip) or a chunk was sent masked while it was still draining,
     * the client kept those chunks with everything below void-y as air
     * until a relog or /fpac reload. Players saw a "missing chunk" gap,
     * and walking into it left them stuck and rubber-banding because the
     * server still had solid blocks there. These chunks are now tracked and
     * re-sent once protection is off (see FPAntiFreeCam#healStaleFlatChunks).
     */
    private final Map<UUID, Set<Long>> flatMaskedChunks = new ConcurrentHashMap<>();

    private static final class MaskedChunk {
        /** Bit i = section (minSection + i) contains filled blocks; bit 63 also covers any higher section. */
        final long sections;
        final int  minSection;
        /**
         * IMPROVEMENT: per section (same index as the bits above), which of its
         * 64 4×4×4 sub-cells hold filled blocks. Bit = sx | sy << 2 | sz << 4.
         */
        final long[] subMasks;
        /**
         * BUGFIX (flicker): written by a CHUNK_DATA send, so every sub-cell not
         * in subMasks is real on the client. False for a record only
         * markMaskedCell made.
         */
        final boolean sent;

        MaskedChunk(long sections, int minSection, long[] subMasks, boolean sent) {
            this.sections = sections;
            this.minSection = minSection;
            this.subMasks = subMasks;
            this.sent = sent;
        }

        boolean has(int sectionY) {
            int idx = sectionY - minSection;
            if (idx < 0) return false;
            return (sections & (1L << Math.min(idx, 63))) != 0;
        }

        /** True if a send left this block real on the client. idx = section index from minSection. */
        boolean isReal(int idx, int lx, int ly, int lz) {
            if (!sent || idx < 0 || idx >= 63) return false;
            return idx >= subMasks.length || (subMasks[idx] & (1L << ((lx >> 2) | (ly >> 2) << 2 | (lz >> 2) << 4))) == 0;
        }
    }

    /**
     * NEW: packets about one entity that must be dropped while it's hidden at
     * packet level (players, cancelled spawns). Checked against the hider's
     * per-viewer blocked set; an empty set costs one map lookup.
     */
    private static final Set<PacketType.Play.Server> ENTITY_PACKETS;
    static {
        Set<PacketType.Play.Server> s = new HashSet<>();
        s.add(PacketType.Play.Server.ENTITY_RELATIVE_MOVE);
        s.add(PacketType.Play.Server.ENTITY_RELATIVE_MOVE_AND_ROTATION);
        s.add(PacketType.Play.Server.ENTITY_TELEPORT);
        s.add(PacketType.Play.Server.ENTITY_POSITION_SYNC);
        s.add(PacketType.Play.Server.ENTITY_ROTATION);
        s.add(PacketType.Play.Server.ENTITY_HEAD_LOOK);
        s.add(PacketType.Play.Server.ENTITY_VELOCITY);
        s.add(PacketType.Play.Server.ENTITY_METADATA);
        s.add(PacketType.Play.Server.ENTITY_EQUIPMENT);
        s.add(PacketType.Play.Server.ENTITY_ANIMATION);
        s.add(PacketType.Play.Server.ENTITY_STATUS);
        s.add(PacketType.Play.Server.ENTITY_EFFECT);
        s.add(PacketType.Play.Server.REMOVE_ENTITY_EFFECT);
        s.add(PacketType.Play.Server.UPDATE_ATTRIBUTES);
        s.add(PacketType.Play.Server.SET_PASSENGERS);
        s.add(PacketType.Play.Server.ENTITY_SOUND_EFFECT);
        ENTITY_PACKETS = s;
    }

    /**
     * PERF: Set of packet types that this listener actually handles.
     * Checked BEFORE any Bukkit API calls (getPlayer, getWorld, hasPermission)
     * so that the ~90% of outbound packets we don't care about (chat, tab list,
     * keep-alive, entity metadata, etc.) skip all processing with zero overhead.
     */
    private static final Set<PacketType.Play.Server> HANDLED_TYPES;
    static {
        Set<PacketType.Play.Server> s = new HashSet<>();
        s.add(PacketType.Play.Server.CHUNK_DATA);
        s.add(PacketType.Play.Server.BLOCK_CHANGE);
        s.add(PacketType.Play.Server.MULTI_BLOCK_CHANGE);
        s.add(PacketType.Play.Server.UPDATE_LIGHT); // NEW (1.5.4): light exploit
        s.add(PacketType.Play.Server.BLOCK_ENTITY_DATA);
        s.add(PacketType.Play.Server.BLOCK_ACTION);
        s.add(PacketType.Play.Server.EFFECT);
        s.add(PacketType.Play.Server.SOUND_EFFECT);
        s.add(PacketType.Play.Server.NAMED_SOUND_EFFECT);
        s.add(PacketType.Play.Server.ENTITY_SOUND_EFFECT);
        s.add(PacketType.Play.Server.PARTICLE);
        s.add(PacketType.Play.Server.SPAWN_ENTITY);
        s.add(PacketType.Play.Server.SPAWN_LIVING_ENTITY);
        s.add(PacketType.Play.Server.SPAWN_EXPERIENCE_ORB);
        s.add(PacketType.Play.Server.SPAWN_PAINTING);
        s.add(PacketType.Play.Server.UNLOAD_CHUNK);
        s.add(PacketType.Play.Server.RESPAWN);
        s.add(PacketType.Play.Server.JOIN_GAME);
        s.add(PacketType.Play.Server.ENTITY_RELATIVE_MOVE);
        s.add(PacketType.Play.Server.ENTITY_RELATIVE_MOVE_AND_ROTATION);
        s.add(PacketType.Play.Server.ENTITY_TELEPORT);
        s.add(PacketType.Play.Server.ENTITY_POSITION_SYNC);
        s.add(PacketType.Play.Server.DESTROY_ENTITIES);
        // NEW: line-of-sight EntityHider.
        s.add(PacketType.Play.Server.SPAWN_PLAYER);
        s.add(PacketType.Play.Server.PLAYER_INFO);
        s.add(PacketType.Play.Server.PLAYER_INFO_REMOVE);
        s.addAll(ENTITY_PACKETS);
        HANDLED_TYPES = s;
    }

    /**
     * PERF: Cached reflection Field for Column.tileEntities.
     * Resolved once instead of on every CHUNK_DATA packet.
     */
    private static final Field TILE_ENTITIES_FIELD;
    static {
        Field f = null;
        try {
            f = Column.class.getDeclaredField("tileEntities");
            f.setAccessible(true);
        } catch (Exception ignored) {}
        TILE_ENTITIES_FIELD = f;
    }

    public ChunkListener(FPAntiFreeCam plugin) {
        this.plugin = plugin;
        this.smartFill = new SmartFillEngine(plugin);
    }

    /**
     * BUGFIX: entityYCache previously had no eviction path at all —
     * removeEntityFromCache()/clearEntityCache() existed but were never
     * called anywhere, so every spawned mob/item/orb/painting stayed in this
     * map for the lifetime of the server even after despawning. On a server
     * with active farms or heavy natural spawning this grew unbounded.
     *
     * Paper servers (including Folia) evict entries per-entity through
     * {@link EntityRemoveListener}. This method is the fallback for Spigot: it's
     * called periodically from FPAntiFreeCam's existing 60s cleanup task and
     * cross-checks every cached ID against the set of currently-loaded
     * entities across all worlds, dropping anything no longer present.
     * MUST be called on the main/global thread — World#getEntities() is not
     * thread-safe off it.
     *
     * BUGFIX (Folia): there is no single "main thread" on Folia — every entity
     * belongs to a region thread, and calling getEntityId() on it from the
     * global region scheduler throws "Accessing entity state off owning
     * region's thread". On Folia this scan is skipped entirely; eviction is
     * handled per-entity by {@link EntityRemoveListener} instead, which runs
     * on the entity's own region thread.
     */
    public void pruneStaleCache() {
        if (entityYCache.isEmpty()) return;
        if (PlatformUtil.isFolia()) return;
        Set<Integer> liveIds = new HashSet<>();
        for (World world : Bukkit.getWorlds()) {
            for (Entity e : world.getEntities()) {
                liveIds.add(e.getEntityId());
            }
        }
        entityYCache.keySet().removeIf(id -> !liveIds.contains(id));
    }

    // ── PacketEvents entry point ──────────────────────────────────────────

    @Override
    public void onPacketSend(PacketSendEvent event) {
        // PERF: Check packet type FIRST — this is a cheap enum identity check.
        // Avoids calling Bukkit.getPlayer(), player.getWorld(), player.hasPermission(),
        // and player.getGameMode() for the vast majority of outbound packets
        // (chat, tab list, keep-alive, entity metadata, etc.).
        if (!(event.getPacketType() instanceof PacketType.Play.Server type)) return;
        if (!HANDLED_TYPES.contains(type)) return;

        User user = event.getUser();
        if (user == null) return;

        UUID uuid = user.getUUID();
        if (uuid == null) return;

        // NEW: the Freecam check's fake sign (block + text) must reach the
        // client as a sign, never as void-y / Smart Fill / Anti-Xray rock.
        if (type == PacketType.Play.Server.BLOCK_CHANGE || type == PacketType.Play.Server.BLOCK_ENTITY_DATA) {
            FreecamDetector detector = plugin.getFreecamDetector();
            if (detector != null && detector.hasPendingProbe(uuid) && isFreecamProbePacket(event, uuid, type, detector)) {
                return;
            }
        }

        // NEW: line-of-sight EntityHider, Netty side. Runs before every
        // world/protection gate, because LOS hiding works in every world.
        EntityHider hider = plugin.getEntityHider();
        if (ENTITY_PACKETS.contains(type)) {
            if (hider != null && hider.hasBlocked(uuid)) cancelIfBlockedEntity(event, uuid, type, hider);
            if (type != PacketType.Play.Server.ENTITY_SOUND_EFFECT || event.isCancelled()) return;
        }
        if (type == PacketType.Play.Server.PLAYER_INFO_REMOVE || type == PacketType.Play.Server.PLAYER_INFO) {
            if (hider != null && hider.hasInfoMarks(uuid)) suppressOwnInfoRemove(event, uuid, type, hider);
            return;
        }
        // Client-side chunk lifecycle: keep the masked-chunk record in sync.
        if (type == PacketType.Play.Server.UNLOAD_CHUNK) {
            try {
                WrapperPlayServerUnloadChunk unload = new WrapperPlayServerUnloadChunk(event);
                forgetChunk(uuid, unload.getChunkX(), unload.getChunkZ());
                forgetFlatMasked(uuid, unload.getChunkX(), unload.getChunkZ());
                TerrainProtection tp = plugin.getTerrainProtection();
                if (tp != null) tp.forgetChunk(uuid, unload.getChunkX(), unload.getChunkZ());
                AntiXrayEngine xray = plugin.getAntiXrayEngine();
                if (xray != null) xray.forgetChunk(uuid, unload.getChunkX(), unload.getChunkZ());
            } catch (Exception ignored) {}
            return;
        }
        if (type == PacketType.Play.Server.RESPAWN || type == PacketType.Play.Server.JOIN_GAME) {
            maskedChunks.remove(uuid); // client drops every chunk on respawn/world change
            flatMaskedChunks.remove(uuid);
            plugin.forgetTerrainProtection(uuid); // NEW (terrain protection): worked out again at the new spot
            // BUGFIX (1.5.6): a death respawn fires no teleport, so the fill and
            // sight from the death spot stayed. The respawn chunks then only got
            // the near radius instead of the join sphere, and storage blocks
            // around the respawn spot were sent as stone / deepslate until a rejoin.
            SmartFillReveal sfr = plugin.getSmartFillReveal();
            if (sfr != null) sfr.clearSight(uuid);
            if (hider != null) hider.onClientReset(uuid); // and every entity
            AntiXrayEngine xray = plugin.getAntiXrayEngine();
            if (xray != null) xray.cleanupPlayer(uuid); // hidden ores and reveals went with those chunks
            return;
        }
        if (type == PacketType.Play.Server.DESTROY_ENTITIES) {
            if (hider != null) {
                try {
                    hider.onDestroyPacket(uuid, new WrapperPlayServerDestroyEntities(event).getEntityIds());
                } catch (Exception ignored) {}
            }
            return;
        }

        Player player = Bukkit.getPlayer(uuid);
        if (player == null || !player.isOnline()) return;

        // NEW: spawn packets are decided here for every world, before the
        // freecam gates below: line-of-sight hiding isn't tied to worlds.list.
        if (type == PacketType.Play.Server.SPAWN_ENTITY
                || type == PacketType.Play.Server.SPAWN_LIVING_ENTITY
                || type == PacketType.Play.Server.SPAWN_EXPERIENCE_ORB
                || type == PacketType.Play.Server.SPAWN_PAINTING
                || type == PacketType.Play.Server.SPAWN_PLAYER) {
            handleEntitySpawn(event, player, type, hider);
            return;
        }

        World world = player.getWorld();
        // NEW: Anti-Xray has its own per-world config, so it has to run for
        // block packets even where the freecam gate below returns early
        // (world not in worlds.list, or protection / Smart Fill off).
        boolean blockPacket = type == PacketType.Play.Server.CHUNK_DATA
                || type == PacketType.Play.Server.BLOCK_CHANGE
                || type == PacketType.Play.Server.MULTI_BLOCK_CHANGE;
        AntiXrayEngine xray = plugin.getAntiXrayEngine();
        boolean xrayActive = blockPacket && xray != null && xray.isActiveFor(player);

        // BUGFIX: a block Anti-Xray sends as a fake block (shulker box, chest
        // in hidden-blocks) must not get its block entity data or lid
        // animation either, in any world where Anti-Xray runs.
        if ((type == PacketType.Play.Server.BLOCK_ENTITY_DATA || type == PacketType.Play.Server.BLOCK_ACTION)
                && xray != null && xray.isActiveFor(player) && cancelIfXrayMasked(event, player, type, xray)) {
            return;
        }
        // BUGFIX: block break particles (effect 2001) carry the broken block's
        // id and are sent before it turns to air, so anyone in range learned
        // the real ore behind a wall. Give them the fake block's id instead.
        if (type == PacketType.Play.Server.EFFECT && xray != null && xray.isActiveFor(player)) {
            maskBreakEffect(event, player, xray);
        }

        if (world == null || !plugin.isWorldProtected(world.getName())) {
            if (xrayActive) handleBlockPacket(event, player, type, false);
            return;
        }

        if (!plugin.isProtectionActive(player) && !plugin.isSmartFillActiveFor(player)) {
            // This chunk goes out unmasked, so it replaces any masked copy.
            if (type == PacketType.Play.Server.CHUNK_DATA) forgetFlatMaskedFromPacket(event, uuid);
            if (xrayActive) handleBlockPacket(event, player, type, false);
            return;
        }

        if (blockPacket) {
            // NEW (terrain protection): changes on the faked surface never reach the client.
            if (type != PacketType.Play.Server.CHUNK_DATA && plugin.isTerrainProtected(uuid)
                    && dropTerrainBlockChanges(event, player, type)) {
                return;
            }
            if (xrayActive) {
                handleBlockPacket(event, player, type, true);
            } else if (type == PacketType.Play.Server.CHUNK_DATA) {
                handleChunkFreecam(event, player);
            } else if (type == PacketType.Play.Server.BLOCK_CHANGE) {
                handleBlockChange(event, player);
            } else {
                handleMultiBlockChange(event, player);
            }
        } else if (type == PacketType.Play.Server.BLOCK_ENTITY_DATA) {
            handleBlockEntityData(event, player);
        } else if (type == PacketType.Play.Server.UPDATE_LIGHT) {
            handleUpdateLight(event, player);
        } else if (type == PacketType.Play.Server.BLOCK_ACTION) {
            handleBlockAction(event, player);
        } else if (type == PacketType.Play.Server.EFFECT) {
            handleEffect(event, player);
        } else if (type == PacketType.Play.Server.SOUND_EFFECT
                || type == PacketType.Play.Server.NAMED_SOUND_EFFECT) {
            handleSoundEffect(event, player);
        } else if (type == PacketType.Play.Server.ENTITY_SOUND_EFFECT) {
            handleEntitySoundEffect(event, player);
        } else if (type == PacketType.Play.Server.PARTICLE) {
            handleParticle(event, player);
        }
    }

    @Override
    public void onPacketReceive(PacketReceiveEvent event) {
        // No inbound packets need modification
    }

    private static boolean isFreecamProbePacket(PacketSendEvent event, UUID uuid, PacketType.Play.Server type,
                                                FreecamDetector detector) {
        try {
            Vector3i pos = type == PacketType.Play.Server.BLOCK_CHANGE
                    ? new WrapperPlayServerBlockChange(event).getBlockPosition()
                    : new WrapperPlayServerBlockEntityData(event).getPosition();
            return pos != null && detector.isProbeBlock(uuid, pos);
        } catch (Exception e) {
            return false;
        }
    }

    // ── Anti-Xray pass (NEW) ──────────────────────────────────────────────

    /**
     * NEW: CHUNK_DATA / BLOCK_CHANGE / MULTI_BLOCK_CHANGE with Anti-Xray on.
     * Runs the existing void-y / Smart Fill handler first (if freecamPass),
     * then Anti-Xray on whatever that left. The handlers have many early
     * returns, so they're called as a whole instead of having Anti-Xray
     * bolted onto each exit.
     *
     * <p>PacketEvents hands every new wrapper of the same type the previous
     * wrapper's data (getLastUsedWrapper), so the wrappers built here see the
     * column / block ids exactly as the freecam pass left them, and
     * markForReEncode writes out the combined result.
     */
    private void handleBlockPacket(PacketSendEvent event, Player player, PacketType.Play.Server type,
                                   boolean freecamPass) {
        AntiXrayEngine xray = plugin.getAntiXrayEngine();
        if (xray == null) return;
        // BUGFIX: if Anti-Xray fails before the freecam handler ran, still run
        // it, so a broken Anti-Xray pass can never leak the void-y / Smart Fill area.
        boolean freecamDone = !freecamPass;
        try {
            if (type == PacketType.Play.Server.CHUNK_DATA) {
                freecamDone = true; // set first: the handler itself must not run twice
                if (freecamPass) handleChunkFreecam(event, player);
                WrapperPlayServerChunkData wrapper = new WrapperPlayServerChunkData(event);
                Column column = wrapper.getColumn();
                BaseChunk[] sections = column != null ? column.getChunks() : null;
                if (sections == null) return;
                boolean[] dirty = new boolean[sections.length];
                if (xray.processChunk(player, sections, column.getX(), column.getZ(), dirty)) {
                    normalizeSections(sections, dirty);
                    stripXrayTileEntities(column, player, xray);
                    event.markForReEncode(true);
                }
            } else if (type == PacketType.Play.Server.BLOCK_CHANGE) {
                int before = new WrapperPlayServerBlockChange(event).getBlockId();
                freecamDone = true; // set first: the handler itself must not run twice
                if (freecamPass) handleBlockChange(event, player);
                if (event.isCancelled()) return; // NEW (1.5.4): dropped as hidden
                WrapperPlayServerBlockChange wrapper = new WrapperPlayServerBlockChange(event);
                Vector3i pos = wrapper.getBlockPosition();
                if (pos == null) return;
                int id = wrapper.getBlockId();
                int out = xray.processBlockChange(player, pos.getX(), pos.getY(), pos.getZ(), id,
                        id != before);
                if (out != id) {
                    wrapper.setBlockID(out);
                    event.markForReEncode(true);
                }
            } else {
                WrapperPlayServerMultiBlockChange.EncodedBlock[] pre = new WrapperPlayServerMultiBlockChange(event).getBlocks();
                int[] before = null;
                if (pre != null) {
                    before = new int[pre.length];
                    for (int i = 0; i < pre.length; i++) before[i] = pre[i] != null ? pre[i].getBlockId() : 0;
                }
                freecamDone = true; // set first: the handler itself must not run twice
                if (freecamPass) handleMultiBlockChange(event, player);
                if (event.isCancelled()) return; // NEW (1.5.4): every entry was hidden
                WrapperPlayServerMultiBlockChange wrapper = new WrapperPlayServerMultiBlockChange(event);
                WrapperPlayServerMultiBlockChange.EncodedBlock[] post = wrapper.getBlocks();
                // NEW (1.5.4): the freecam pass may drop hidden entries, so line
                // the original ids up again by entry instead of by index.
                if (pre != null && before != null && post != null && post.length != pre.length) {
                    java.util.IdentityHashMap<Object, Integer> at = new java.util.IdentityHashMap<>(pre.length * 2);
                    for (int i = 0; i < pre.length; i++) if (pre[i] != null) at.put(pre[i], before[i]);
                    int[] kept = new int[post.length];
                    for (int i = 0; i < post.length; i++) {
                        Integer id = post[i] != null ? at.get(post[i]) : null;
                        kept[i] = id != null ? id : (post[i] != null ? post[i].getBlockId() : 0);
                    }
                    before = kept;
                }
                if (xray.processMultiBlockChange(player, post, before)) {
                    event.markForReEncode(true);
                }
            }
        } catch (Exception e) {
            plugin.dbg("Anti-Xray " + type + " error for " + player.getName() + ": " + e.getMessage());
            if (!freecamDone) {
                if (type == PacketType.Play.Server.CHUNK_DATA) handleChunkFreecam(event, player);
                else if (type == PacketType.Play.Server.BLOCK_CHANGE) handleBlockChange(event, player);
                else handleMultiBlockChange(event, player);
            }
        }
    }

    // BUGFIX: there used to be a voidFloorFor() here that made Anti-Xray skip
    // everything at/below void-y while Smart Fill / void hiding was active,
    // "leaving it to Smart Fill". But Smart Fill shows everything within its
    // reveal radius (28 blocks) as real, ores included, regardless of line of
    // sight - so a player in a deep tunnel saw every ore around them. Anti-Xray
    // now always runs after the freecam pass: whatever that pass replaced is
    // no longer an ore id and is skipped, every ore it left real is masked.

    // ── CHUNK_DATA ────────────────────────────────────────────────────────

    private void handleChunkData(PacketSendEvent event, Player player) {
        plugin.incrementPacketsProcessed();
        WrappedBlockState replacement = plugin.getReplacementBlock();
        if (replacement == null) return;

        WrapperPlayServerChunkData wrapper;
        try {
            wrapper = new WrapperPlayServerChunkData(event);
        } catch (Exception e) {
            plugin.dbg("ChunkData wrapper error for " + player.getName() + ": " + e.getMessage());
            return;
        }

        Column    column;
        BaseChunk[] sections;
        try {
            column   = wrapper.getColumn();
            sections = column != null ? column.getChunks() : null;
        } catch (Exception e) {
            plugin.dbg("Column access error: " + e.getMessage());
            return;
        }

        if (sections == null) return;

        World  world         = player.getWorld();
        int    minY          = world.getMinHeight();
        String worldName     = world.getName();
        int    hardFloorY    = plugin.getVoidY(worldName); // absolute, always-hidden vault floor
        int    replacementId = plugin.getReplacementBlockId();
        boolean smartFillEnabled = plugin.isSmartFillEnabledFor(player);

        // BUGFIX: "useSmartFill" and the surface-triggered playerHiddenState
        // used to be the SAME on/off switch, and the masked range never went
        // above hardFloorY. That meant (a) Smart Fill only ever covered the
        // exact same range flat mode did, leaving every cave between void-y
        // and protection-y completely unmasked, and (b) the moment a player
        // dropped below deep-deactivation-y (normal underground play),
        // protection went fully off and NOTHING was masked anymore, not
        // even the void-y floor. Smart Fill's whole point is to keep hiding
        // distant caves/bases while the player is freely mining nearby, so
        // its activation must not be tied to the player's own surface
        // exposure state at all. See FPAntiFreeCam.isSmartFillActiveFor() -
        // by default (always-on: true) it only depends on world/bypass, not
        // playerHiddenState.
        boolean smartFillActive = smartFillEnabled && plugin.isSmartFillActiveFor(player);
        boolean fullProtection  = plugin.isProtectionActive(player);

        if (!smartFillEnabled) {
            // Legacy flat mode: unchanged from the original behavior. Masks
            // everything at/below hardFloorY, but ONLY while the player is
            // in the surface-triggered "hidden" state, exactly like before
            // Smart Fill existed.
            if (!fullProtection || minY > hardFloorY) {
                forgetFlatMasked(player.getUniqueId(), column);
                return;
            }

            boolean modified      = false;
            long    replacedCount = 0;
            boolean[] dirty       = new boolean[sections.length]; // NEW (1.5.4): palette pass

            for (int si = 0; si < sections.length; si++) {
                BaseChunk section = sections[si];
                if (section == null) continue;
                if (section.isEmpty() && replacementId == 0) continue;

                int sectionBaseY = minY + si * 16;
                if (sectionBaseY > hardFloorY) continue;

                for (int ly = 0; ly < 16; ly++) {
                    int worldY = sectionBaseY + ly;
                    if (worldY > hardFloorY) break;

                    for (int lx = 0; lx < 16; lx++) {
                        for (int lz = 0; lz < 16; lz++) {
                            try {
                                // PERF: the raw id instead of section.get, which copies the state for every block.
                                int id = section.getBlockId(lx, ly, lz);
                                if (id != replacementId && (replacementId != 0 || knownId(id) != 0)) {
                                    section.set(lx, ly, lz, replacement);
                                    replacedCount++;
                                    modified = true;
                                    dirty[si] = true;
                                }
                            } catch (Exception ignored) {}
                        }
                    }
                }
            }

            if (plugin.isPieChartProtectionEnabled() && column != null) {
                if (stripTileEntitiesBelow(column, hardFloorY, null, minY)) modified = true;
            }

            if (modified) {
                normalizeSections(sections, dirty);
                try { wrapper.setIgnoreOldData(true); } catch (Exception ignored) {}
                event.markForReEncode(true);
                plugin.incrementChunksModified();
                plugin.addBlocksReplaced(replacedCount);
                rememberFlatMasked(player.getUniqueId(), column);
                if (plugin.isDebug()) plugin.dbg("CHUNK_DATA modified for " + player.getName()
                        + " (" + replacedCount + " blocks, flat, tile entities stripped)");
            } else {
                forgetFlatMasked(player.getUniqueId(), column);
            }
            return;
        }

        // Smart Fill mode
        forgetFlatMasked(player.getUniqueId(), column); // this send replaces any flat-masked copy
        if (!smartFillActive) return; // nothing to hide for this player right now

        int ceilingY = Math.max(hardFloorY, plugin.getSmartFillCeilingY());
        // NEW (follow-terrain): columns under a hill or mountain mask up to
        // their natural cover, above ceiling-y. Worked out with the palette.
        boolean followTerrain = plugin.isFollowTerrainWorld(world);
        if (minY > ceilingY && !followTerrain) return;

        SmartFillEngine.ColumnPalette palette = null;
        int chunkX = 0, chunkZ = 0;
        try {
            chunkX = column.getX();
            chunkZ = column.getZ();
            palette = smartFill.getOrBuildPalette(worldName, chunkX, chunkZ,
                    sections, minY, ceilingY, followTerrain);
        } catch (Exception e) {
            plugin.dbg("SmartFill palette error: " + e.getMessage());
        }
        final int chunkTop = SmartFillEngine.chunkMaskTop(palette, ceilingY);
        final short[] cover = palette != null ? palette.coverTop : null;
        if (minY > chunkTop) return;

        SmartFillReveal reveal = plugin.getSmartFillReveal();
        org.bukkit.Location pLoc = player.getLocation();
        int pBX = pLoc.getBlockX();
        int pBY = pLoc.getBlockY();
        int pBZ = pLoc.getBlockZ();
        UUID playerId = player.getUniqueId();
        // BUGFIX (flicker): what the last send of this chunk left real on the
        // client stays real (isClientReal), while the player is near it.
        Map<Long, MaskedChunk> prevMap = maskedChunks.get(playerId);
        MaskedChunk prev = prevMap != null ? prevMap.get(columnKey(column.getX(), column.getZ())) : null;
        if (prev != null && (!prev.sent || prev.minSection != minY >> 4)) prev = null;
        long stickySq = reveal != null ? (long) reveal.getFarOnlyDistance() * reveal.getFarOnlyDistance() : 0;

        boolean modified      = false;
        long    replacedCount = 0;
        long    maskedBits    = 0;
        long[]  subMasks      = new long[Math.min(sections.length, 64)];
        // NEW (1.5.4): which blocks were replaced, per section (4096 bits), for the light pass.
        long[][] replacedBits = new long[sections.length][];

        for (int si = 0; si < sections.length; si++) {
            BaseChunk section = sections[si];
            if (section == null) continue;

            int sectionBaseY = minY + si * 16;
            if (sectionBaseY > chunkTop) continue;
            long replacedBefore = replacedCount;
            long gx = axisGap(pBX, chunkX << 4), gy = axisGap(pBY, sectionBaseY), gz = axisGap(pBZ, chunkZ << 4);
            MaskedChunk sticky = prev != null && gx * gx + gy * gy + gz * gz <= stickySq ? prev : null;

            for (int ly = 0; ly < 16; ly++) {
                int worldY = sectionBaseY + ly;
                if (worldY > chunkTop) break;

                for (int lx = 0; lx < 16; lx++) {
                    int worldX = (chunkX << 4) | lx;

                    for (int lz = 0; lz < 16; lz++) {
                    int worldZ = (chunkZ << 4) | lz;
                    if (worldY > ceilingY && (cover == null || worldY > cover[(lz << 4) | lx])) continue;
                try {
                                // PERF: the raw id instead of section.get, which copies the state for every block.
                                int currentId = section.getBlockId(lx, ly, lz);

                                // IMPROVEMENT: shallow surface structures
                                // (PvP arenas, crystal holes, player-built
                                // rooms) are exempted entirely - roof,
                                // floor, and interior - before either the
                                // hard-floor or camouflage-band logic below
                                // gets a say. See isExemptSurfaceStructure's
                                // javadoc and config.yml's surface-structures
                                // comment for why this can't just be a flat
                                // Y cutoff.
                                if (smartFill.isExemptSurfaceStructure(palette, lx, lz, worldY)) continue;

                if (worldY <= hardFloorY) {
                    // BUGFIX: this used to be "always masked,
                    // no reveal exception" on the theory that
                    // the vault floor should never be visible
                    // to anyone. But Smart Fill's activation
                    // is no longer coupled to the player's
                    // own playerHiddenState, so a player
                // genuinely playing/mining at or below
                // void-y had their OWN surroundings
                // replaced with flat air with no way to
                    // see them - showing up as pure black
                    // void or, wherever real terrain dipped
                        // below void-y near the surface (beaches,
                                    // ravines, ocean floors), as floating
                        // pillars of terrain sticking up above
                        // the artificial void line. Apply the
                        // same proximity/look reveal used by the
                                    // camouflage band above it, so the vault
                        // stays invisible to anyone far away or
                        // above (freecam) but looks completely
                        // normal to whoever is actually standing
                        // there.
                        if (reveal != null && reveal.isAirRevealed(
                                worldX, worldY, worldZ, playerId, pBX, pBY, pBZ)) {
                            continue; // player is physically here - show the real block
                        }
                        if (sticky != null && sticky.isReal(si, lx, ly, lz)) continue;
                        // IMPROVEMENT: fill with the depth-adaptive palette
                        // (same one the camouflage band above uses) instead
                        // of flat air. Flat air this deep, with no nearby
                        // light source, rendered as a solid black mass from
                        // a distance - just as obvious a "something is being
                        // hidden here" signal as showing the real terrain
                        // would be. An endless stretch of deepslate blends
                        // in and gives nothing away.
                        WrappedBlockState hardFloorFill = palette != null
                                ? smartFill.selectState(palette, worldX, worldY, worldZ)
                                : smartFill.getDefaultState(worldName, worldY);
                        if (currentId != hardFloorFill.getGlobalId()
                                && (hardFloorFill.getGlobalId() != 0 || knownId(currentId) != 0)) {
                            section.set(lx, ly, lz, hardFloorFill);
                                        replacedCount++;
                            modified = true;
                            subMasks[Math.min(si, 63)] |= 1L << ((lx >> 2) | (ly >> 2) << 2 | (lz >> 2) << 4);
                            markReplaced(replacedBits, si, lx, ly, lz);
                        }
                continue;
                }

                                // Smart Fill camouflage band
                                if (SmartFillEngine.isSafeTerrainId(currentId)) continue; // already looks natural

                                // BUGFIX: previously anything between hardFloorY and
                                // ceilingY that wasn't "safe terrain" got filled
                                // unconditionally, including open sky above shallow
                                // beaches/oceans that just happen to sit below
                                // ceilingY (protection-y). That produced a floating
                                // stone blanket hovering over water/sand at the
                                // real surface. Skip filling anywhere with no solid
                                // roof above it in the real column - only genuine
                                // roofed-over cave pockets get camouflaged.
                                if (smartFill.isOpenToSky(palette, lx, lz, worldY)) continue;

                                if (reveal != null && reveal.isAirRevealed(
                                        worldX, worldY, worldZ, playerId, pBX, pBY, pBZ)) {
                                    continue; // near/looked-at -> show the real block
                                }
                                if (sticky != null && sticky.isReal(si, lx, ly, lz)) continue;

                            WrappedBlockState fill = palette != null
                                    ? smartFill.selectState(palette, worldX, worldY, worldZ)
                                    : smartFill.getDefaultState(worldName, worldY);
                            section.set(lx, ly, lz, fill);
                            replacedCount++;
                            modified = true;
                            subMasks[Math.min(si, 63)] |= 1L << ((lx >> 2) | (ly >> 2) << 2 | (lz >> 2) << 4);
                            markReplaced(replacedBits, si, lx, ly, lz);
                        } catch (Exception ignored) {}
                    }
                }
            }
            if (replacedCount != replacedBefore) maskedBits |= 1L << Math.min(si, 63);
        }

        if (plugin.isPieChartProtectionEnabled() && column != null) {
            boolean tileModified = stripTileEntitiesBelow(column, chunkTop, replacedBits, minY);
            if (tileModified) modified = true;
        }

        recordMaskedChunk(playerId, chunkX, chunkZ, maskedBits, minY >> 4, subMasks);

        if (modified) {
            boolean[] dirty = new boolean[sections.length];
            for (int si = 0; si < sections.length; si++) dirty[si] = replacedBits[si] != null;
            normalizeSections(sections, dirty);
            try {
                if (darkenReplaced(wrapper.getLightData(), replacedBits)) {
                    if (plugin.isDebug()) plugin.dbg("CHUNK_DATA light cleared at filled blocks for " + player.getName());
                }
            } catch (Exception e) {
                plugin.dbg("CHUNK_DATA light error: " + e.getMessage());
            }
            try { wrapper.setIgnoreOldData(true); } catch (Exception ignored) {}
            event.markForReEncode(true);
            plugin.incrementChunksModified();
            plugin.addBlocksReplaced(replacedCount);
            if (plugin.isDebug()) plugin.dbg("CHUNK_DATA modified for " + player.getName()
                    + " (" + replacedCount + " blocks, smart-fill, tile entities stripped)");
        }
    }

    // ── Terrain protection (NEW) ──────────────────────────────────────────

    /** NEW (terrain protection): the freecam pass for a chunk: void-y / Smart Fill, then the fake surface. */
    private void handleChunkFreecam(PacketSendEvent event, Player player) {
        handleChunkData(event, player);
        try {
            applyTerrainProtection(event, player);
        } catch (Exception e) {
            plugin.dbg("Terrain protection chunk error for " + player.getName() + ": " + e.getMessage());
        }
    }

    /**
     * NEW (terrain protection): the player is sealed in underground, so
     * every surface chunk becomes one cube: stone up to the chunk's highest
     * natural ground, topped with its most common surface block simplified
     * (SmartFillEngine#terrainTop), air above. The fake floor under the cube
     * follows the chunk's own ground (TerrainProtection#SURFACE_DEPTH under
     * its low columns), so cubes follow the terrain and there is no flat
     * stone layer underground. Builds, trees, water and block entities are
     * gone, and light and heightmaps match the cube. Sections that end up
     * all stone or all air are swapped as a whole; only the floor and top
     * sections are set block by block.
     */
    private void applyTerrainProtection(PacketSendEvent event, Player player) {
        UUID id = player.getUniqueId();
        TerrainProtection tp = plugin.getTerrainProtection();
        World world = player.getWorld();
        if (tp == null || world == null) return;
        TerrainProtection.State state = tp.stateFor(id, world.getUID());
        if (state == null) return;
        WrapperPlayServerChunkData wrapper = new WrapperPlayServerChunkData(event);
        Column column = wrapper.getColumn();
        BaseChunk[] sections = column != null ? column.getChunks() : null;
        if (sections == null) return;
        int cx = column.getX(), cz = column.getZ();
        if (state.isReal(cx, cz)) {
            tp.forgetChunk(id, cx, cz); // sent real now
            return;
        }
        int minY = world.getMinHeight();
        int height = sections.length * 16;
        int stone = SmartFillEngine.terrainStoneId();
        if (stone < 0) return;

        // Ground per column: the highest natural ground. Water, seagrass and
        // kelp aren't ground, so they turn to air like everything else that
        // isn't. The cube sits at the highest ground, topped with the most
        // common surface block of the chunk.
        int[] heights = new int[256];
        int cols = 0, top = Integer.MIN_VALUE;
        int[] kinds = new int[8], counts = new int[8];
        int n = 0;
        for (int col = 0; col < 256; col++) {
            int lx = col & 15, lz = col >> 4;
            scan:
            for (int si = sections.length - 1; si >= 0; si--) {
                BaseChunk s = sections[si];
                if (s == null || s.isEmpty()) continue;
                int base = minY + (si << 4);
                for (int ly = 15; ly >= 0; ly--) {
                    int t = SmartFillEngine.terrainTop(s.getBlockId(lx, ly, lz));
                    if (t == -2) continue;
                    int y = base + ly;
                    heights[cols++] = y;
                    if (y > top) top = y;
                    int k = 0;
                    while (k < n && kinds[k] != t) k++;
                    if (k < n || n < kinds.length) {
                        if (k == n) { kinds[n] = t; counts[n++] = 0; }
                        counts[k]++;
                    }
                    break scan;
                }
            }
        }
        // Low end of the chunk's ground, skipping the lowest eighth so one
        // cave mouth or well doesn't drag the floor down.
        int groundFloor = Integer.MIN_VALUE;
        if (cols > 0) {
            Arrays.sort(heights, 0, cols);
            groundFloor = heights[cols >> 3] - TerrainProtection.SURFACE_DEPTH;
        }
        int floor = state.floorFor(cx, cz, groundFloor);
        if (floor < minY - 1) floor = minY - 1;
        if (floor >= minY + height - 2) return;
        // No ground above the floor (the player's air reaches past it, or
        // the chunk has none): a one-block stone lid, so the real surface
        // under the floor never shows. Trees, builds and water above go.
        int topId = stone;
        if (top > floor && n > 0) {
            int best = 0;
            for (int k = 1; k < n; k++) if (counts[k] > counts[best]) best = k;
            topId = kinds[best];
        } else {
            top = floor + 1;
        }

        boolean[] dirty = new boolean[sections.length];
        long replaced = 0;
        for (int si = 0; si < sections.length; si++) {
            int base = minY + (si << 4);
            if (base + 15 <= floor) continue;
            BaseChunk s = sections[si];
            if (s == null) continue;
            if (s.isEmpty() && base > top) continue; // all air already
            boolean allStone = base > floor && base + 15 < top;
            boolean allAir = base > top;
            if ((allStone || allAir) && s instanceof Chunk_v1_18 sec) {
                int want = allStone ? stone : 0;
                if (isUniform(sec, want)) continue;
                sections[si] = new Chunk_v1_18(allStone ? 4096 : 0,
                        new DataPalette(new SingletonPalette(want), null, PaletteType.CHUNK), sec.getBiomeData());
                replaced += 4096;
                continue;
            }
            for (int ly = 0; ly < 16; ly++) {
                int y = base + ly;
                if (y <= floor) continue;
                int want = y < top ? stone : y == top ? topId : 0;
                for (int col = 0; col < 256; col++) {
                    int lx = col & 15, lz = col >> 4;
                    if (s.getBlockId(lx, ly, lz) == want) continue;
                    s.set(lx, ly, lz, want);
                    dirty[si] = true;
                    replaced++;
                }
            }
        }
        int[] ground = new int[256];
        Arrays.fill(ground, top);
        boolean tiles = stripTileEntitiesAbove(column, floor);
        tp.remember(id, cx, cz, floor, top);
        if (replaced == 0 && !tiles) return;

        normalizeSections(sections, dirty);
        try {
            relightTerrain(wrapper.getLightData(), minY, floor, ground, true);
        } catch (Exception e) {
            plugin.dbg("Terrain protection light error: " + e.getMessage());
        }
        rewriteHeightmaps(column, minY, height, ground);
        try { wrapper.setIgnoreOldData(true); } catch (Exception ignored) {}
        event.markForReEncode(true);
        plugin.incrementChunksModified();
        plugin.addBlocksReplaced(replaced);
        if (plugin.isDebug()) plugin.dbg("CHUNK_DATA " + cx + "," + cz + " terrain protection for " + player.getName()
                + " (" + replaced + " blocks, floor Y=" + floor + ")");
    }

    /** True if the section is already one block everywhere (singleton palette). */
    private static boolean isUniform(Chunk_v1_18 s, int state) {
        DataPalette dp = s.getChunkData();
        return dp != null && dp.storage == null && dp.palette instanceof SingletonPalette
                && dp.palette.idToState(0) == state;
    }

    private boolean stripTileEntitiesAbove(Column column, int floor) {
        try {
            TileEntity[] tes = column.getTileEntities();
            if (tes == null || tes.length == 0 || TILE_ENTITIES_FIELD == null) return false;
            List<TileEntity> kept = new ArrayList<>(tes.length);
            for (TileEntity te : tes) {
                if (te != null && te.getY() > floor) continue;
                kept.add(te);
            }
            if (kept.size() == tes.length) return false;
            TILE_ENTITIES_FIELD.set(column, kept.toArray(new TileEntity[0]));
            return true;
        } catch (Exception e) {
            plugin.dbg("Terrain protection tile entity strip error: " + e.getMessage());
            return false;
        }
    }

    /** Above the floor: no block light, full sky light over the ground, none in it. */
    private static void relightTerrain(LightData light, int minY, int floor, int[] ground, boolean sky) {
        if (light == null) return;
        relight(light.getBlockLightMask(), light.getBlockLightArray(), minY, floor, ground, false);
        if (sky) relight(light.getSkyLightMask(), light.getSkyLightArray(), minY, floor, ground, true);
    }

    private static final int[] NO_GROUND = new int[256];

    private static void relight(BitSet mask, byte[][] arrays, int minY, int floor, int[] ground, boolean sky) {
        if (mask == null || arrays == null) return;
        int slot = 0;
        for (int li = mask.nextSetBit(0); li >= 0 && slot < arrays.length; li = mask.nextSetBit(li + 1), slot++) {
            int base = minY + ((li - 1) << 4); // light index 0 is the section below the world
            if (base + 15 <= floor) continue;
            byte[] nib = arrays[slot];
            if (nib == null || nib.length < 2048) continue;
            byte[] out = null;
            for (int ly = 0; ly < 16; ly++) {
                int y = base + ly;
                if (y <= floor) continue;
                for (int col = 0; col < 256; col++) {
                    int want = sky && y > ground[col] ? 15 : 0;
                    int i = (ly << 8) | col;
                    byte cur = (out != null ? out : nib)[i >> 1];
                    int have = (i & 1) == 0 ? cur & 0x0F : (cur >> 4) & 0x0F;
                    if (have == want) continue;
                    if (out == null) out = nib.clone(); // may be shared with other viewers
                    out[i >> 1] = (byte) ((i & 1) == 0 ? (cur & 0xF0) | want : (cur & 0x0F) | (want << 4));
                }
            }
            if (out != null) arrays[slot] = out;
        }
    }

    private static final String[] TERRAIN_HEIGHTMAPS = { "WORLD_SURFACE", "MOTION_BLOCKING", "MOTION_BLOCKING_NO_LEAVES" };

    /**
     * Heightmaps to the fake ground, or rain and snow would still stop at
     * the removed trees and roofs. Arrays of an unexpected size are left alone.
     */
    private void rewriteHeightmaps(Column column, int minY, int height, int[] ground) {
        try {
            if (!column.hasHeightMaps()) return;
            int bits = 32 - Integer.numberOfLeadingZeros(height);
            int per = 64 / bits;
            int len = (256 + per - 1) / per;
            long mask = (1L << bits) - 1;
            long[] packed = new long[len];
            for (int col = 0; col < 256; col++) {
                long v = Math.max(0, Math.min(height, ground[col] + 1 - minY));
                packed[col / per] |= (v & mask) << ((col % per) * bits);
            }
            Map<com.github.retrooper.packetevents.protocol.world.chunk.HeightmapType, long[]> map = column.getHeightmaps();
            if (map != null) {
                for (Map.Entry<com.github.retrooper.packetevents.protocol.world.chunk.HeightmapType, long[]> e : map.entrySet()) {
                    String key = e.getKey().getSerializationKey();
                    if (e.getValue() == null || e.getValue().length != len) continue;
                    for (String k : TERRAIN_HEIGHTMAPS) if (k.equals(key)) { e.setValue(packed.clone()); break; }
                }
            }
            com.github.retrooper.packetevents.protocol.nbt.NBTCompound nbt = column.getHeightMaps();
            if (nbt != null) {
                for (String k : TERRAIN_HEIGHTMAPS) {
                    com.github.retrooper.packetevents.protocol.nbt.NBTLongArray t = nbt.getTagOfTypeOrNull(k,
                            com.github.retrooper.packetevents.protocol.nbt.NBTLongArray.class);
                    if (t != null && t.getValue() != null && t.getValue().length == len) {
                        nbt.setTag(k, new com.github.retrooper.packetevents.protocol.nbt.NBTLongArray(packed.clone()));
                    }
                }
            }
        } catch (Exception e) {
            plugin.dbg("Terrain protection heightmap error: " + e.getMessage());
        }
    }

    /**
     * NEW (terrain protection): a BLOCK_CHANGE / MULTI_BLOCK_CHANGE entry on
     * the faked surface is dropped, the way the hidden Smart Fill band does
     * it. True if the whole packet is gone (cancelled) and nothing else has
     * to run for it.
     */
    private boolean dropTerrainBlockChanges(PacketSendEvent event, Player player,
                                            PacketType.Play.Server type) {
        UUID id = player.getUniqueId();
        UUID worldId = player.getWorld().getUID();
        try {
            if (type == PacketType.Play.Server.BLOCK_CHANGE) {
                Vector3i pos = new WrapperPlayServerBlockChange(event).getBlockPosition();
                if (pos == null || !plugin.isTerrainHidden(id, worldId, pos.getX(), pos.getY(), pos.getZ())) {
                    return false;
                }
                event.setCancelled(true);
                if (plugin.isDebug()) plugin.dbg("BLOCK_CHANGE dropped at " + pos + " (terrain protection) for " + player.getName());
                return true;
            }
            WrapperPlayServerMultiBlockChange wrapper = new WrapperPlayServerMultiBlockChange(event);
            WrapperPlayServerMultiBlockChange.EncodedBlock[] blocks = wrapper.getBlocks();
            if (blocks == null) return false;
            List<WrapperPlayServerMultiBlockChange.EncodedBlock> kept = null;
            for (int i = 0; i < blocks.length; i++) {
                WrapperPlayServerMultiBlockChange.EncodedBlock b = blocks[i];
                if (b != null && !plugin.isTerrainHidden(id, worldId, b.getX(), b.getY(), b.getZ())) {
                    if (kept != null) kept.add(b);
                    continue;
                }
                if (kept == null) {
                    kept = new ArrayList<>(blocks.length);
                    for (int j = 0; j < i; j++) if (blocks[j] != null) kept.add(blocks[j]);
                }
            }
            if (kept == null) return false;
            if (kept.isEmpty()) {
                event.setCancelled(true);
                if (plugin.isDebug()) plugin.dbg("MULTI_BLOCK_CHANGE dropped (terrain protection) for " + player.getName());
                return true;
            }
            wrapper.setBlocks(kept.toArray(new WrapperPlayServerMultiBlockChange.EncodedBlock[0]));
            event.markForReEncode(true);
            return false;
        } catch (Exception e) {
            plugin.dbg("Terrain protection " + type + " error: " + e.getMessage());
            return false;
        }
    }

    // ── Palette (NEW 1.5.4) ───────────────────────────────────────────────

    /**
     * NEW (1.5.4): palette exploit. Trouser-Streak NewerNewChunks and Glazed
     * read a section's palette, not just its blocks. PacketEvents only ever
     * appends to it, so after the fill the palette still lists the real
     * blocks (diamond ore, chests, a base) with nothing using them, and the
     * fill block sits at the end. Changed sections are rebuilt the way vanilla
     * saves them: palette in first-use order, no unused entries. The non-air
     * count is redone too, since fill over cave_air left it too low, and a
     * count of 0 makes the client skip the section.
     *
     * @param dirty sections to check (null = all)
     */
    private static void normalizeSections(BaseChunk[] sections, boolean[] dirty) {
        for (int si = 0; si < sections.length; si++) {
            if (dirty != null && (si >= dirty.length || !dirty[si])) continue;
            try {
                normalizeSection(sections[si]);
            } catch (Exception ignored) {} // leave the section as it was
        }
    }

    private static void normalizeSection(BaseChunk section) {
        if (!(section instanceof Chunk_v1_18 s)) return;
        DataPalette dp = s.getChunkData();
        Palette p = dp.palette;
        BaseStorage st = dp.storage;
        if (st == null || p instanceof SingletonPalette || p instanceof GlobalPalette) return;
        int size = p.size();
        if (size <= 0 || size > 256) return;

        int len = PaletteType.CHUNK.getStorageSize();
        int[] remap = new int[size];
        Arrays.fill(remap, -1);
        int[] states = new int[size];
        int[] counts = new int[size];
        int n = 0;
        boolean clean = true;
        for (int i = 0; i < len; i++) {
            int id = st.get(i);
            if (id < 0 || id >= size) return; // corrupt, don't touch it
            int to = remap[id];
            if (to < 0) {
                int state = p.idToState(id);
                to = -1;
                for (int k = 0; k < n; k++) if (states[k] == state) { to = k; break; }
                if (to < 0) { to = n; states[n++] = state; }
                if (to != id) clean = false;
                remap[id] = to;
            }
            counts[to]++;
        }
        if (n != size) clean = false;

        int nonAir = 0;
        for (int k = 0; k < n; k++) {
            if (!WrappedBlockState.getByGlobalId(states[k], false).getType().isAir()) nonAir += counts[k];
        }
        if (s.getBlockCount() != nonAir) s.setBlockCount(nonAir);
        if (clean) return;

        if (n == 1) {
            dp.palette = new SingletonPalette(states[0]);
            dp.storage = null;
            return;
        }
        int bits = 32 - Integer.numberOfLeadingZeros(n - 1);
        Palette np;
        if (bits <= PaletteType.CHUNK.getMaxBitsPerEntryForList()) {
            bits = PaletteType.CHUNK.getMaxBitsPerEntryForList();
            np = new ListPalette(bits, Arrays.copyOf(states, n));
        } else {
            MapPalette mp = new MapPalette(bits);
            for (int k = 0; k < n; k++) mp.stateToId(states[k]);
            np = mp;
        }
        BitStorage ns = new BitStorage(bits, len);
        for (int i = 0; i < len; i++) ns.set(i, remap[st.get(i)]);
        dp.palette = np;
        dp.storage = ns;
    }

    // ── Light (NEW 1.5.4) ─────────────────────────────────────────────────

    private static void markReplaced(long[][] bits, int si, int lx, int ly, int lz) {
        long[] b = bits[si];
        if (b == null) b = bits[si] = new long[64];
        int i = (ly << 8) | (lz << 4) | lx;
        b[i >> 6] |= 1L << (i & 63);
    }

    /** dy = blocks above the world's min Y. */
    private static boolean isReplaced(long[][] bits, int dy, int lx, int lz) {
        int si = dy >> 4;
        if (dy < 0 || si >= bits.length || bits[si] == null) return false;
        int i = ((dy & 15) << 8) | (lz << 4) | lx;
        return (bits[si][i >> 6] & (1L << (i & 63))) != 0;
    }

    /**
     * NEW (1.5.4): light exploit. Chunk Finder clients (Autism/Anubis "Dog+",
     * Krypton, Glazed) read block light the server sends with each chunk: a
     * torch-lit base or a lava pocket gives itself away under fake stone. Both
     * light values are cleared at every block Smart Fill replaced, so the fill
     * is as dark as real rock. Light arrays have one extra section below the
     * world, so section si is light index si + 1, and arrays only exist for
     * set mask bits (packed in order).
     */
    private static boolean darkenReplaced(LightData light, long[][] replacedBits) {
        if (light == null) return false;
        boolean changed = darken(light.getBlockLightMask(), light.getBlockLightArray(), replacedBits);
        if (darken(light.getSkyLightMask(), light.getSkyLightArray(), replacedBits)) changed = true;
        return changed;
    }

    private static boolean darken(BitSet mask, byte[][] arrays, long[][] replacedBits) {
        if (mask == null || arrays == null) return false;
        boolean changed = false;
        int slot = 0;
        for (int li = mask.nextSetBit(0); li >= 0 && slot < arrays.length; li = mask.nextSetBit(li + 1), slot++) {
            int si = li - 1;
            if (si < 0 || si >= replacedBits.length || replacedBits[si] == null) continue;
            byte[] nib = arrays[slot];
            if (nib == null || nib.length < 2048) continue;
            long[] b = replacedBits[si];
            byte[] out = null;
            for (int w = 0; w < 64; w++) {
                long word = b[w];
                while (word != 0) {
                    int i = (w << 6) | Long.numberOfTrailingZeros(word);
                    word &= word - 1;
                    byte cur = (out != null ? out : nib)[i >> 1];
                    byte nv = (byte) ((i & 1) == 0 ? cur & 0xF0 : cur & 0x0F);
                    if (nv == cur) continue;
                    if (out == null) out = nib.clone(); // the array may be shared with other viewers
                    out[i >> 1] = nv;
                }
            }
            if (out != null) {
                arrays[slot] = out;
                changed = true;
            }
        }
        return changed;
    }

    /**
     * NEW (1.5.4): light updates (torches, lava, glowstone placed or broken)
     * reach the client on their own, after the block change itself was dropped.
     * Block light in hidden, unrevealed 4×4×4 cells of masked chunks is
     * cleared, the same way the chunk send does it.
     */
    private void handleUpdateLight(PacketSendEvent event, Player player) {
        plugin.incrementPacketsProcessed();
        try {
            if (!plugin.isSmartFillEnabledFor(player) || !plugin.isSmartFillActiveFor(player)) return;
            WrapperPlayServerUpdateLight wrapper = new WrapperPlayServerUpdateLight(event);
            // PERF: world read once per packet.
            World world = player.getWorld();
            // NEW (terrain protection): a torch or lava on the faked surface
            // must not light it up; same light as the chunk send.
            int terrainFloor = plugin.terrainFloor(player.getUniqueId(), world.getUID(),
                    wrapper.getX(), wrapper.getZ());
            if (terrainFloor != Integer.MIN_VALUE && wrapper.getLightData() != null) {
                TerrainProtection tp = plugin.getTerrainProtection();
                TerrainProtection.Faked f = tp != null ? tp.faked(player.getUniqueId(), wrapper.getX(), wrapper.getZ()) : null;
                int[] ground = null;
                if (f != null) {
                    ground = new int[256];
                    Arrays.fill(ground, f.top);
                }
                // Not faked by us yet: only the block light can be cleared safely.
                relightTerrain(wrapper.getLightData(), world.getMinHeight(), terrainFloor,
                        ground != null ? ground : NO_GROUND, ground != null);
                event.markForReEncode(true);
            }
            Map<Long, MaskedChunk> m = maskedChunks.get(player.getUniqueId());
            MaskedChunk mc = m != null ? m.get(columnKey(wrapper.getX(), wrapper.getZ())) : null;
            if (mc == null || mc.sections == 0) return;
            LightData light = wrapper.getLightData();
            if (light == null) return;
            BitSet mask = light.getBlockLightMask();
            byte[][] arrays = light.getBlockLightArray();
            if (mask == null || arrays == null) return;

            SmartFillReveal reveal = plugin.getSmartFillReveal();
            org.bukkit.Location pLoc = player.getLocation();
            int pBX = pLoc.getBlockX(), pBY = pLoc.getBlockY(), pBZ = pLoc.getBlockZ();
            UUID playerId = player.getUniqueId();
            int baseX = wrapper.getX() << 4, baseZ = wrapper.getZ() << 4;
            boolean changed = false;
            int slot = 0;
            for (int li = mask.nextSetBit(0); li >= 0 && slot < arrays.length; li = mask.nextSetBit(li + 1), slot++) {
                int idx = li - 1;
                if (idx < 0 || idx >= mc.subMasks.length) continue;
                long cells = mc.subMasks[idx];
                if (cells == 0) continue;
                byte[] nib = arrays[slot];
                if (nib == null || nib.length < 2048) continue;
                int baseY = (mc.minSection + idx) << 4;
                byte[] out = null;
                for (long c = cells; c != 0; c &= c - 1) {
                    int bit = Long.numberOfTrailingZeros(c);
                    int sx = bit & 3, sy = (bit >> 2) & 3, sz = (bit >> 4) & 3;
                    if (reveal != null && reveal.isSubCellRevealed(playerId,
                            (baseX >> 2) + sx, (baseY >> 2) + sy, (baseZ >> 2) + sz, pBX, pBY, pBZ)) continue;
                    for (int y = sy << 2; y < (sy << 2) + 4; y++) {
                        for (int z = sz << 2; z < (sz << 2) + 4; z++) {
                            for (int x = sx << 2; x < (sx << 2) + 4; x++) {
                                int i = (y << 8) | (z << 4) | x;
                                byte cur = (out != null ? out : nib)[i >> 1];
                                byte nv = (byte) ((i & 1) == 0 ? cur & 0xF0 : cur & 0x0F);
                                if (nv == cur) continue;
                                if (out == null) out = nib.clone();
                                out[i >> 1] = nv;
                            }
                        }
                    }
                }
                if (out != null) {
                    arrays[slot] = out;
                    changed = true;
                }
            }
            if (changed) {
                event.markForReEncode(true);
                if (plugin.isDebug()) plugin.dbg("UPDATE_LIGHT cleared hidden block light in " + wrapper.getX() + "," + wrapper.getZ()
                        + " for " + player.getName());
            }
        } catch (Exception e) {
            plugin.dbg("UPDATE_LIGHT error: " + e.getMessage());
        }
    }

    /**
     * Strips tile entity entries from the chunk column.
     * In smart-fill mode, strips the tile entities whose block the fill replaced.
     * In flat mode (replacedBits null), strips all tile entities at or below voidY.
     *
     * <p>BUGFIX: Smart Fill passed the tile entity's X/Z to the reveal check,
     * but on 1.18+ those are chunk-local (0-15), so the check measured from
     * near world 0,0 and stripped every chest and sign in the band, even
     * real ones next to the player (invisible chests, blank signs until
     * right-clicked). It also skipped the block pass's exemptions (open
     * sky, surface structures). Now a tile entity goes exactly where its
     * block was replaced, so real blocks always keep theirs.
     */
    private boolean stripTileEntitiesBelow(Column column, int maxY, long[][] replacedBits, int minY) {
        try {
            TileEntity[] tileEntities = column.getTileEntities();
            if (tileEntities == null || tileEntities.length == 0) return false;

            // PERF: only built once something is stripped (most chunks keep all of them).
            List<TileEntity> filtered = null;

            for (int i = 0; i < tileEntities.length; i++) {
                TileEntity te = tileEntities[i];
                if (te == null) continue;
                int teY = te.getY();
                boolean strip = false;
                if (teY <= maxY) {
                    if (replacedBits == null) {
                        strip = true;
                        if (plugin.isDebug()) plugin.dbg("Stripped tile entity at Y=" + teY);
                    } else if (isReplaced(replacedBits, teY - minY, te.getX() & 15, te.getZ() & 15)) {
                        strip = true;
                        if (plugin.isDebug()) plugin.dbg("Stripped smart-fill tile entity at local "
                                + (te.getX() & 15) + "," + teY + "," + (te.getZ() & 15));
                    }
                }
                if (strip) {
                    if (filtered == null) {
                        filtered = new ArrayList<>(tileEntities.length);
                        for (int j = 0; j < i; j++) if (tileEntities[j] != null) filtered.add(tileEntities[j]);
                    }
                } else if (filtered != null) {
                    filtered.add(te);
                }
            }

            if (filtered == null) return false;

            try {
                if (TILE_ENTITIES_FIELD == null) {
                    plugin.dbg("tileEntities Field not resolved at class load — skipping");
                    return false;
                }
                TILE_ENTITIES_FIELD.set(column, filtered.toArray(new TileEntity[0]));
                return true;
            } catch (ReflectiveOperationException | SecurityException ex) {
                plugin.dbg("Could not update tileEntities via reflection: " + ex.getMessage());
                return false;
            }

        } catch (Exception e) {
            plugin.dbg("stripTileEntitiesBelow error: " + e.getMessage());
            return false;
        }
    }

    // ── BLOCK_CHANGE ──────────────────────────────────────────────────────

    private void handleBlockChange(PacketSendEvent event, Player player) {
        plugin.incrementPacketsProcessed();
        WrappedBlockState replacement = plugin.getReplacementBlock();
        if (replacement == null) return;

        try {
            WrapperPlayServerBlockChange wrapper = new WrapperPlayServerBlockChange(event);
            Vector3i pos = wrapper.getBlockPosition();
            if (pos == null) return;

            // PERF: world read once per packet.
            World world = player.getWorld();
            String worldName = world.getName();
            int hardFloorY = plugin.getVoidY(worldName);
            boolean smartFillEnabled = plugin.isSmartFillEnabledFor(player);

            if (!smartFillEnabled) {
                // Legacy flat mode
                if (!plugin.isProtectionActive(player)) return;
                if (pos.getY() > hardFloorY) return;
                int replacementId = plugin.getReplacementBlockId();
                if (wrapper.getBlockState().getGlobalId() != replacementId) {
                    wrapper.setBlockState(replacement);
                    event.markForReEncode(true);
                    plugin.addBlocksReplaced(1);
                    rememberFlatMasked(player.getUniqueId(), pos.getX() >> 4, pos.getZ() >> 4);
                    if (plugin.isDebug()) plugin.dbg("BLOCK_CHANGE modified at " + pos + " for " + player.getName());
                }
                return;
            }

            if (!plugin.isSmartFillActiveFor(player)) return;
            int ceilingY = Math.max(hardFloorY, plugin.getSmartFillCeilingY());
            int lx = pos.getX() & 15, lz = pos.getZ() & 15;
            SmartFillEngine.ColumnPalette palette =
                    smartFill.getCachedPalette(worldName, pos.getX() >> 4, pos.getZ() >> 4);
            // NEW (follow-terrain): this column's masking / reveal tops.
            int maskTop = SmartFillEngine.maskTop(palette, lx, lz, ceilingY);
            int revealTop = SmartFillEngine.revealTop(palette, lx, lz, ceilingY);

            // NEW: a block turning into air may join this player's cave to
            // another one, whatever caused it (WorldEdit, plugins, fluids).
            SmartFillReveal airReveal = plugin.getSmartFillReveal();
            if (airReveal != null && pos.getY() <= revealTop + 2 && wrapper.getBlockState().getType().isAir()) {
                airReveal.onAirSent(player.getUniqueId(), world.getUID(),
                        pos.getX(), pos.getY(), pos.getZ());
            }

            // Invalidate palette cache if block changes near/above the boundary,
            // so a real terrain edit near the surface eventually shows up in
            // future fills instead of the palette going stale forever.
            int sampleCeiling = SmartFillEngine.chunkMaskTop(palette, ceilingY)
                    + (plugin.getSmartFillSampleRadius() + 1) * 16;
            if (pos.getY() > hardFloorY && (pos.getY() <= sampleCeiling
                    || (plugin.isFollowTerrainWorld(world)
                        && SmartFillEngine.coverMayChange(palette, lx, lz, pos.getY(), ceilingY)))) {
                smartFill.invalidate(worldName, pos.getX() >> 4, pos.getZ() >> 4);
            }

            if (pos.getY() > maskTop) return;
            // IMPROVEMENT: shallow surface structures (PvP arenas, crystal
            // holes, player-built rooms) are exempted entirely - see the
            // matching comment in handleChunkData.
            if (smartFill.isExemptSurfaceStructure(palette, pos.getX() & 15, pos.getZ() & 15, pos.getY())) return;

            if (pos.getY() <= hardFloorY) {
                // BUGFIX: see the matching comment in handleChunkData - apply
                // the same proximity/look reveal to the hard floor so a
                // player genuinely playing at/below void-y sees their own
                // real surroundings instead of forced flat air.
                SmartFillReveal hardFloorReveal = plugin.getSmartFillReveal();
                if (hardFloorReveal != null) {
                    org.bukkit.Location pLoc = player.getLocation();
                    if (hardFloorReveal.isAirRevealed(pos.getX(), pos.getY(), pos.getZ(),
                            player.getUniqueId(), pLoc.getBlockX(), pLoc.getBlockY(), pLoc.getBlockZ())
                            || isClientReal(player.getUniqueId(), pos.getX(), pos.getY(), pos.getZ(),
                                    world.getMinHeight() >> 4, pLoc.getBlockX(), pLoc.getBlockY(), pLoc.getBlockZ())) {
                        return; // player is physically here - keep the real block
                    }
                }
                dropHiddenBlockChange(event, player, pos, "hard floor");
                return;
            }

            // BUGFIX: see the matching comment in handleChunkData - never fill
            // a position with no real solid roof above it, even if it's below
            // ceilingY (open sky above a beach/ocean is not a cave).
            if (smartFill.isOpenToSky(palette, pos.getX() & 15, pos.getZ() & 15, pos.getY())) return;

            SmartFillReveal reveal = plugin.getSmartFillReveal();
            if (reveal != null) {
                org.bukkit.Location pLoc = player.getLocation();
                if (reveal.isAirRevealed(pos.getX(), pos.getY(), pos.getZ(),
                        player.getUniqueId(), pLoc.getBlockX(), pLoc.getBlockY(), pLoc.getBlockZ())
                        || isClientReal(player.getUniqueId(), pos.getX(), pos.getY(), pos.getZ(),
                                world.getMinHeight() >> 4, pLoc.getBlockX(), pLoc.getBlockY(), pLoc.getBlockZ())) {
                    return; // near/looked-at -> keep the real block
                }
            }

            dropHiddenBlockChange(event, player, pos, "smart-fill");
        } catch (Exception e) {
            plugin.dbg("BLOCK_CHANGE error: " + e.getMessage());
        }
    }

    /**
     * NEW (1.5.4): block update exploit. Chunk Finder clients (Trouser-Streak
     * NewerNewChunks, Krypton, Glazed) flag chunks that get block updates
     * underground: flowing liquid, growing amethyst, a base being built. Even
     * a faked fill block is still an update, so a hidden, unrevealed update is
     * dropped instead. The cell is marked so the real block is re-sent once
     * the player can actually see the spot.
     */
    private void dropHiddenBlockChange(PacketSendEvent event, Player player, Vector3i pos, String why) {
        event.setCancelled(true);
        markMaskedCell(player.getUniqueId(), pos.getX(), pos.getY(), pos.getZ(),
                player.getWorld().getMinHeight() >> 4);
        plugin.addBlocksReplaced(1);
        if (plugin.isDebug()) plugin.dbg("BLOCK_CHANGE dropped (" + why + ") at " + pos + " for " + player.getName());
    }

    // ── MULTI_BLOCK_CHANGE ────────────────────────────────────────────────

    private void handleMultiBlockChange(PacketSendEvent event, Player player) {
        plugin.incrementPacketsProcessed();
        WrappedBlockState replacement = plugin.getReplacementBlock();
        if (replacement == null) return;

        try {
            WrapperPlayServerMultiBlockChange wrapper = new WrapperPlayServerMultiBlockChange(event);
            WrapperPlayServerMultiBlockChange.EncodedBlock[] blocks = wrapper.getBlocks();
            if (blocks == null) return;

            // PERF: world read once per packet.
            World   world         = player.getWorld();
            String  worldName     = world.getName();
            int     hardFloorY    = plugin.getVoidY(worldName);
            int     replacementId = plugin.getReplacementBlockId();
            boolean smartFillEnabled = plugin.isSmartFillEnabledFor(player);

            boolean modified      = false;
            int     replacedCount = 0;

            if (!smartFillEnabled) {
                // Legacy flat mode
                if (!plugin.isProtectionActive(player)) return;
                for (WrapperPlayServerMultiBlockChange.EncodedBlock block : blocks) {
                    if (block == null || block.getY() > hardFloorY) continue;
                    if (block.getBlockId() != replacementId) {
                        block.setBlockId(replacementId);
                        replacedCount++;
                        modified = true;
                        rememberFlatMasked(player.getUniqueId(), block.getX() >> 4, block.getZ() >> 4);
                    }
                }
                if (modified) {
                    event.markForReEncode(true);
                    plugin.addBlocksReplaced(replacedCount);
                    if (plugin.isDebug()) plugin.dbg("MULTI_BLOCK_CHANGE modified for " + player.getName()
                            + " (" + replacedCount + " blocks, flat)");
                }
                return;
            }

            if (!plugin.isSmartFillActiveFor(player)) return;
            int ceilingY = Math.max(hardFloorY, plugin.getSmartFillCeilingY());

            SmartFillEngine.ColumnPalette palette = null;
            for (WrapperPlayServerMultiBlockChange.EncodedBlock b : blocks) {
                if (b != null) {
                    palette = smartFill.getCachedPalette(worldName, b.getX() >> 4, b.getZ() >> 4);
                    break;
                }
            }
            SmartFillReveal reveal = plugin.getSmartFillReveal();
            // PERF: the player's position is only read once an entry needs the reveal test.
            org.bukkit.Location pLoc = null;
            int pBX = 0, pBY = 0, pBZ = 0;
            UUID playerId = player.getUniqueId();
            // NEW (follow-terrain): per-column masking tops in this chunk.
            final int chunkTop = SmartFillEngine.chunkMaskTop(palette, ceilingY);
            final int revealChunkTop = Math.max(chunkTop,
                    palette != null && palette.revealTop != null ? palette.maxReveal : ceilingY);
            boolean coverEdit = false;
            // NEW (1.5.4): hidden entries are dropped, not faked - see dropHiddenBlockChange.
            int minSection = world.getMinHeight() >> 4;
            List<WrapperPlayServerMultiBlockChange.EncodedBlock> kept = null;

            // NEW: same as BLOCK_CHANGE: air arriving from any cause re-runs
            // the fill. One air block per packet is enough.
            if (reveal != null) {
                UUID worldId = world.getUID();
                for (WrapperPlayServerMultiBlockChange.EncodedBlock block : blocks) {
                    if (block == null || block.getY() > revealChunkTop + 2) continue;
                    int id = block.getBlockId();
                    if (id != 0 && !WrappedBlockState.getByGlobalId(id, false).getType().isAir()) continue;
                    reveal.onAirSent(playerId, worldId, block.getX(), block.getY(), block.getZ());
                    break;
                }
            }

            for (int i = 0; i < blocks.length; i++) {
                WrapperPlayServerMultiBlockChange.EncodedBlock block = blocks[i];
                if (block == null) continue;
                if (palette != null && palette.coverTop != null && !coverEdit
                        && SmartFillEngine.coverMayChange(palette, block.getX() & 15, block.getZ() & 15,
                                block.getY(), ceilingY)) {
                    coverEdit = true;
                }
                boolean keep = true;
                boolean hide = block.getY() <= SmartFillEngine.maskTop(palette, block.getX() & 15, block.getZ() & 15, ceilingY)
                        // IMPROVEMENT: shallow surface structures (PvP arenas,
                        // crystal holes, player-built rooms) are exempted entirely -
                        // see the matching comment in handleChunkData.
                        && !smartFill.isExemptSurfaceStructure(palette, block.getX() & 15, block.getZ() & 15, block.getY())
                        // BUGFIX: see the matching comment in handleChunkData - never
                        // hide a position with no real solid roof above it (the hard
                        // floor ignores this, same as before).
                        && (block.getY() <= hardFloorY
                            || !smartFill.isOpenToSky(palette, block.getX() & 15, block.getZ() & 15, block.getY()));
                if (hide && reveal != null) {
                    if (pLoc == null) {
                        pLoc = player.getLocation();
                        pBX = pLoc.getBlockX(); pBY = pLoc.getBlockY(); pBZ = pLoc.getBlockZ();
                    }
                    hide = !reveal.isAirRevealed(block.getX(), block.getY(), block.getZ(), playerId, pBX, pBY, pBZ)
                            && !isClientReal(playerId, block.getX(), block.getY(), block.getZ(), minSection, pBX, pBY, pBZ);
                }
                if (hide) {
                    keep = false;
                }
                if (keep) {
                    if (kept != null) kept.add(block);
                    continue;
                }
                if (kept == null) {
                    kept = new ArrayList<>(blocks.length);
                    for (int j = 0; j < i; j++) if (blocks[j] != null) kept.add(blocks[j]);
                }
                markMaskedCell(playerId, block.getX(), block.getY(), block.getZ(), minSection);
                replacedCount++;
                modified = true;
            }

            // Follow-terrain: a mountain roof dug out (or built) by this edit
            // changes the column's cover; rebuild on the next chunk send.
            if (coverEdit && plugin.isFollowTerrainWorld(world)) {
                for (WrapperPlayServerMultiBlockChange.EncodedBlock b : blocks) {
                    if (b != null) { smartFill.invalidate(worldName, b.getX() >> 4, b.getZ() >> 4); break; }
                }
            }

            if (modified) {
                plugin.addBlocksReplaced(replacedCount);
                if (kept == null || kept.isEmpty()) {
                    event.setCancelled(true);
                } else {
                    wrapper.setBlocks(kept.toArray(new WrapperPlayServerMultiBlockChange.EncodedBlock[0]));
                    event.markForReEncode(true);
                }
                if (plugin.isDebug()) plugin.dbg("MULTI_BLOCK_CHANGE dropped " + replacedCount + " hidden blocks for "
                        + player.getName() + (event.isCancelled() ? " (whole packet)" : ""));
            }
        } catch (Exception e) {
            plugin.dbg("MULTI_BLOCK_CHANGE error: " + e.getMessage());
        }
    }

    private boolean cancelIfXrayMasked(PacketSendEvent event, Player player, PacketType.Play.Server type,
                                       AntiXrayEngine xray) {
        try {
            Vector3i pos = type == PacketType.Play.Server.BLOCK_ENTITY_DATA
                    ? new WrapperPlayServerBlockEntityData(event).getPosition()
                    : new WrapperPlayServerBlockAction(event).getBlockPosition();
            if (pos == null || !xray.isMasked(player, pos.getX(), pos.getY(), pos.getZ())) return false;
            event.setCancelled(true);
            if (plugin.isDebug()) plugin.dbg("Anti-Xray " + type + " cancelled at " + pos + " for " + player.getName());
            return true;
        } catch (Exception e) {
            plugin.dbg("Anti-Xray " + type + " error: " + e.getMessage());
            return false;
        }
    }

    /** Level event id for block break particles + sound; data is the block state id. */
    private static final int EFFECT_BLOCK_BREAK = 2001;

    private void maskBreakEffect(PacketSendEvent event, Player player, AntiXrayEngine xray) {
        try {
            WrapperPlayServerEffect wrapper = new WrapperPlayServerEffect(event);
            if (wrapper.getType() != EFFECT_BLOCK_BREAK) return;
            Vector3i pos = wrapper.getPosition();
            if (pos == null) return;
            int fake = xray.maskedFakeId(player, pos.getX(), pos.getY(), pos.getZ());
            if (fake <= 0 || fake == wrapper.getData()) return;
            wrapper.setData(fake);
            event.markForReEncode(true);
            if (plugin.isDebug()) plugin.dbg("Anti-Xray break effect masked at " + pos + " for " + player.getName());
        } catch (Exception e) {
            plugin.dbg("Anti-Xray EFFECT error: " + e.getMessage());
        }
    }

    /** BUGFIX: drops block entities of blocks Anti-Xray just masked in this column. */
    private boolean stripXrayTileEntities(Column column, Player player, AntiXrayEngine xray) {
        try {
            TileEntity[] tes = column.getTileEntities();
            if (tes == null || tes.length == 0 || TILE_ENTITIES_FIELD == null) return false;
            List<TileEntity> kept = new ArrayList<>(tes.length);
            // BUGFIX: tile entity X/Z are chunk-local on 1.18+, so this checked chunk 0,0.
            int bx = column.getX() << 4, bz = column.getZ() << 4;
            for (TileEntity te : tes) {
                if (te != null && xray.isMasked(player, bx | (te.getX() & 15), te.getY(),
                        bz | (te.getZ() & 15))) continue;
                kept.add(te);
            }
            if (kept.size() == tes.length) return false;
            TILE_ENTITIES_FIELD.set(column, kept.toArray(new TileEntity[0]));
            return true;
        } catch (Exception e) {
            plugin.dbg("Anti-Xray tile entity strip error: " + e.getMessage());
            return false;
        }
    }

    // ── BLOCK_ENTITY_DATA (NEW) ───────────────────────────────────────────

    /**
     * BYPASS FIX: Cancel tile entity update packets sent for positions at or
     * below voidY. These are sent by the server when a block entity's data
     * changes (e.g. a chest is opened/closed, a furnace starts smelting).
     *
     * <p>Without this interception, a FreeCam client positioned above protectionY
     * would still receive NBT data for underground chests/furnaces — leaking
     * base contents even though the block itself appears as air.
     */
    private void handleBlockEntityData(PacketSendEvent event, Player player) {
        plugin.incrementPacketsProcessed();
        try {
            WrapperPlayServerBlockEntityData wrapper = new WrapperPlayServerBlockEntityData(event);
            Vector3i pos = wrapper.getPosition();
            if (pos == null) return;
            // NEW (terrain protection): chests and signs on the faked surface are gone.
            if (plugin.isTerrainHidden(player.getUniqueId(), player.getWorld().getUID(),
                    pos.getX(), pos.getY(), pos.getZ())) {
                event.setCancelled(true);
                return;
            }
            if (!plugin.isPieChartProtectionEnabled()) return;

            if (cancelIfShouldHide(event, player, pos.getY(), pos.getX(), pos.getZ())) {
                if (plugin.isDebug()) plugin.dbg("BLOCK_ENTITY_DATA cancelled at " + pos + " for " + player.getName());
            }
        } catch (Exception e) {
            plugin.dbg("BLOCK_ENTITY_DATA error: " + e.getMessage());
        }
    }

    /**
     * Cancel block action packets (chest lid, furnace, note block, etc.) for
     * hidden positions so clients cannot infer underground block types.
     */
    private void handleBlockAction(PacketSendEvent event, Player player) {
        plugin.incrementPacketsProcessed();
        try {
            WrapperPlayServerBlockAction wrapper = new WrapperPlayServerBlockAction(event);
            Vector3i pos = wrapper.getBlockPosition();
            if (pos == null) return;

            if (cancelIfShouldHide(event, player, pos.getY(), pos.getX(), pos.getZ())) {
                if (plugin.isDebug()) plugin.dbg("BLOCK_ACTION cancelled at " + pos + " for " + player.getName());
            }
        } catch (Exception e) {
            plugin.dbg("BLOCK_ACTION error: " + e.getMessage());
        }
    }

    /** Block break particles, chest smoke, piston effects, etc. */
    private void handleEffect(PacketSendEvent event, Player player) {
        plugin.incrementPacketsProcessed();
        try {
            WrapperPlayServerEffect wrapper = new WrapperPlayServerEffect(event);
            Vector3i pos = wrapper.getPosition();
            if (pos == null) return;

            if (cancelIfHiddenHardFloor(event, player, pos.getX(), pos.getY(), pos.getZ())) {
                if (plugin.isDebug()) plugin.dbg("EFFECT cancelled at " + pos + " for " + player.getName());
            }
        } catch (Exception e) {
            plugin.dbg("EFFECT error: " + e.getMessage());
        }
    }

    /** Positional sounds such as doors, chests, note blocks, and redstone. */
    private void handleSoundEffect(PacketSendEvent event, Player player) {
        plugin.incrementPacketsProcessed();
        try {
            WrapperPlayServerSoundEffect wrapper = new WrapperPlayServerSoundEffect(event);
            Vector3i pos = wrapper.getEffectPosition();
            if (pos == null) return;

            // The sound packet stores coordinates as fixed-point (block * 8).
            int bx = Math.floorDiv(pos.getX(), 8);
            int by = Math.floorDiv(pos.getY(), 8);
            int bz = Math.floorDiv(pos.getZ(), 8);
            if (cancelIfHiddenHardFloor(event, player, bx, by, bz)) {
                if (plugin.isDebug()) plugin.dbg("SOUND_EFFECT cancelled at " + pos + " for " + player.getName());
            }
        } catch (Exception e) {
            plugin.dbg("SOUND_EFFECT error: " + e.getMessage());
        }
    }

    /** Sounds bound to entities (e.g. mobs/items in hidden underground farms). */
    private void handleEntitySoundEffect(PacketSendEvent event, Player player) {
        plugin.incrementPacketsProcessed();
        try {
            WrapperPlayServerEntitySoundEffect wrapper = new WrapperPlayServerEntitySoundEffect(event);
            int entityId = wrapper.getEntityId();

            // Look up the cached spawn position instead of calling world.getEntities() on the Netty thread.
            int[] cached = entityYCache.get(entityId);
            if (cached == null) return; // unknown entity, let it through

            if (cancelIfHiddenHardFloor(event, player, cached[0], cached[1], cached[2], false)) {
                if (plugin.isDebug()) plugin.dbg("ENTITY_SOUND_EFFECT cancelled for entity #"
                        + entityId + " at Y=" + cached[1]
                        + " for " + player.getName());
            }
        } catch (Exception e) {
            plugin.dbg("ENTITY_SOUND_EFFECT error: " + e.getMessage());
        }
    }

    /** Particles such as redstone dust, portal effects, or block hit particles. */
    private void handleParticle(PacketSendEvent event, Player player) {
        plugin.incrementPacketsProcessed();
        try {
            WrapperPlayServerParticle wrapper = new WrapperPlayServerParticle(event);
            Vector3d pos = wrapper.getPosition();
            if (pos == null) return;

            if (cancelIfHiddenHardFloor(event, player, (int) Math.floor(pos.getX()),
                    (int) Math.floor(pos.getY()), (int) Math.floor(pos.getZ()))) {
                if (plugin.isDebug()) plugin.dbg("PARTICLE cancelled at " + pos + " for " + player.getName());
            }
        } catch (Exception e) {
            plugin.dbg("PARTICLE error: " + e.getMessage());
        }
    }

    /**
     * NEW: entity spawn packets, Netty side. Caches the position for later
     * ENTITY_SOUND_EFFECT, then lets {@link EntityHider} decide: the hidden
     * zone (void-y / Smart Fill, pie-chart-protection) plus line of sight.
     * A cancelled spawn is re-sent by the hider's next check.
     */
    private void handleEntitySpawn(PacketSendEvent event, Player player,
                                   PacketType.Play.Server type, EntityHider hider) {
        plugin.incrementPacketsProcessed();
        try {
            int entityId;
            UUID entityUuid;
            Vector3d pos;
            boolean isPlayer;
            String typeKey = null;
            if (type == PacketType.Play.Server.SPAWN_PLAYER) {
                // Only 1.19 and 1.20.1 and older; newer versions use SPAWN_ENTITY.
                WrapperPlayServerSpawnPlayer w = new WrapperPlayServerSpawnPlayer(event);
                entityId = w.getEntityId();
                entityUuid = w.getUUID();
                pos = w.getPosition();
                isPlayer = true;
            } else {
                WrapperPlayServerSpawnEntity w = new WrapperPlayServerSpawnEntity(event);
                EntityType et = w.getEntityType();
                isPlayer = et == EntityTypes.PLAYER;
                entityId = w.getEntityId();
                entityUuid = w.getUUID().orElse(null);
                pos = w.getPosition();
                if (et != null) {
                    try {
                        typeKey = et.getName().getKey();
                    } catch (Exception ignored) {}
                }
            }
            if (pos == null) return;
            int[] entityPos = blockPos(pos);
            // Players aren't in this cache: ENTITY_SOUND_EFFECT for a player
            // is their own sound and was never cancelled.
            if (!isPlayer) entityYCache.put(entityId, entityPos);
            if (hider == null) return;

            UUID viewerId = player.getUniqueId();
            // Chunk mode relies on this to hide new entities in the zone, so
            // hide-entities alone also checks it (like the old spawn hider).
            // NEW (terrain protection): players on the faked surface too.
            boolean terrainHidden = plugin.isTerrainHidden(viewerId, player.getWorld().getUID(),
                    entityPos[0], entityPos[1], entityPos[2]);
            boolean zoneHidden = terrainHidden || ((plugin.isPieChartProtectionEnabled() || hider.isEnabled()) && !isPlayer
                    && isEntityPositionHidden(player, entityPos[0], entityPos[1], entityPos[2]));
            if (hider.onSpawnPacket(viewerId, entityId, entityUuid, isPlayer, typeKey,
                    pos.getX(), pos.getY(), pos.getZ(), zoneHidden)) {
                event.setCancelled(true);
                if (plugin.isDebug()) plugin.dbg("Spawn cancelled for entity #" + entityId
                        + (typeKey != null ? " (" + typeKey + ")" : isPlayer ? " (player)" : "")
                        + " at Y=" + entityPos[1] + " for " + player.getName()
                        + (zoneHidden ? " [zone]" : " [sight]"));
            }
        } catch (Exception e) {
            plugin.dbg("SPAWN packet error: " + e.getMessage());
        }
    }

    /**
     * NEW: packets about an entity the client doesn't have (or must not see)
     * are dropped, so nothing re-adds it client-side and no ESP mod picks it
     * up from a movement or metadata packet.
     */
    private void cancelIfBlockedEntity(PacketSendEvent event, UUID viewer,
                                       PacketType.Play.Server type, EntityHider hider) {
        try {
            int id;
            if (type == PacketType.Play.Server.ENTITY_RELATIVE_MOVE) {
                id = new WrapperPlayServerEntityRelativeMove(event).getEntityId();
            } else if (type == PacketType.Play.Server.ENTITY_RELATIVE_MOVE_AND_ROTATION) {
                id = new WrapperPlayServerEntityRelativeMoveAndRotation(event).getEntityId();
            } else if (type == PacketType.Play.Server.ENTITY_TELEPORT) {
                id = new WrapperPlayServerEntityTeleport(event).getEntityId();
            } else if (type == PacketType.Play.Server.ENTITY_POSITION_SYNC) {
                id = new WrapperPlayServerEntityPositionSync(event).getId();
            } else if (type == PacketType.Play.Server.ENTITY_ROTATION) {
                id = new WrapperPlayServerEntityRotation(event).getEntityId();
            } else if (type == PacketType.Play.Server.ENTITY_HEAD_LOOK) {
                id = new WrapperPlayServerEntityHeadLook(event).getEntityId();
            } else if (type == PacketType.Play.Server.ENTITY_VELOCITY) {
                id = new WrapperPlayServerEntityVelocity(event).getEntityId();
            } else if (type == PacketType.Play.Server.ENTITY_METADATA) {
                id = new WrapperPlayServerEntityMetadata(event).getEntityId();
            } else if (type == PacketType.Play.Server.ENTITY_EQUIPMENT) {
                id = new WrapperPlayServerEntityEquipment(event).getEntityId();
            } else if (type == PacketType.Play.Server.ENTITY_ANIMATION) {
                id = new WrapperPlayServerEntityAnimation(event).getEntityId();
            } else if (type == PacketType.Play.Server.ENTITY_STATUS) {
                id = new WrapperPlayServerEntityStatus(event).getEntityId();
            } else if (type == PacketType.Play.Server.ENTITY_EFFECT) {
                id = new WrapperPlayServerEntityEffect(event).getEntityId();
            } else if (type == PacketType.Play.Server.REMOVE_ENTITY_EFFECT) {
                id = new WrapperPlayServerRemoveEntityEffect(event).getEntityId();
            } else if (type == PacketType.Play.Server.UPDATE_ATTRIBUTES) {
                id = new WrapperPlayServerUpdateAttributes(event).getEntityId();
            } else if (type == PacketType.Play.Server.SET_PASSENGERS) {
                id = new WrapperPlayServerSetPassengers(event).getEntityId();
            } else if (type == PacketType.Play.Server.ENTITY_SOUND_EFFECT) {
                id = new WrapperPlayServerEntitySoundEffect(event).getEntityId();
            } else {
                return;
            }
            if (hider.isBlocked(viewer, id)) event.setCancelled(true);
        } catch (Exception ignored) {}
    }

    /**
     * NEW: our own hide+show re-sync of a hidden player makes the server send
     * a tab-list remove followed by an add. Dropping the remove keeps the tab
     * list exactly as it was (the add is a no-op for an entry that's still
     * there). PLAYER_INFO_REMOVE is 1.19.3+; older versions use PLAYER_INFO
     * with the REMOVE_PLAYER action.
     */
    private void suppressOwnInfoRemove(PacketSendEvent event, UUID viewer,
                                       PacketType.Play.Server type, EntityHider hider) {
        try {
            if (type == PacketType.Play.Server.PLAYER_INFO_REMOVE) {
                WrapperPlayServerPlayerInfoRemove w = new WrapperPlayServerPlayerInfoRemove(event);
                List<UUID> ids = w.getProfileIds();
                if (ids == null || ids.isEmpty()) return;
                List<UUID> keep = new ArrayList<>(ids.size());
                for (UUID id : ids) {
                    if (!hider.consumeInfoRemove(viewer, id)) keep.add(id);
                }
                if (keep.size() == ids.size()) return;
                if (keep.isEmpty()) {
                    event.setCancelled(true);
                } else {
                    w.setProfileIds(keep); // other removes in the same packet still apply
                    event.markForReEncode(true);
                }
                return;
            }
            WrapperPlayServerPlayerInfo w = new WrapperPlayServerPlayerInfo(event);
            if (w.getAction() != WrapperPlayServerPlayerInfo.Action.REMOVE_PLAYER) return;
            List<WrapperPlayServerPlayerInfo.PlayerData> data = w.getPlayerDataList();
            if (data == null || data.isEmpty()) return;
            List<WrapperPlayServerPlayerInfo.PlayerData> keep = new ArrayList<>(data.size());
            for (WrapperPlayServerPlayerInfo.PlayerData d : data) {
                UserProfile p = d.getUserProfile();
                UUID id = p != null ? p.getUUID() : null;
                if (id == null || !hider.consumeInfoRemove(viewer, id)) keep.add(d);
            }
            if (keep.size() == data.size()) return;
            if (keep.isEmpty()) {
                event.setCancelled(true);
            } else {
                w.setPlayerDataList(keep);
                event.markForReEncode(true);
            }
        } catch (Exception e) {
            plugin.dbg("PLAYER_INFO suppression error: " + e.getMessage());
        }
    }

    private boolean isAtOrBelowVoidY(Player player, int y) {
        return y <= plugin.getVoidY(player.getWorld().getName());
    }

    /**
     * BUGFIX: this used to only ever check against the hard void-y floor, so
     * chest/door/particle/sound packets for a distant, still-hidden cave or
     * base inside the Smart Fill camouflage band (void-y..ceiling-y) leaked
     * straight through uncancelled — a player couldn't SEE the base through
     * the fake stone, but could still hear a chest open or a redstone
     * particle pop at its exact coordinates. This now checks the same
     * hard-floor-or-camouflage-band logic as block masking, including the
     * proximity/look reveal so a player's OWN nearby chests/doors still
     * sound normal. When no X/Z is available for the packet (e.g. an entity
     * sound that only carries a cached Y), it deliberately does NOT cancel
     * inside the band — guessing wrong there would silence normal sounds for
     * the player's own nearby entities, which is worse than the minor leak
     * of an un-positioned sound.
     */
    private boolean shouldCancelForPosition(Player player, int y, int x, int z) {
        // PERF: every caller has a position (no boxed null x/z any more), the
        // world is read once, and one palette lookup serves both checks.
        UUID playerId = player.getUniqueId();
        World world = player.getWorld();
        // NEW (terrain protection): nothing on the faked surface is real.
        if (plugin.isTerrainProtected(playerId)
                && plugin.isTerrainHidden(playerId, world.getUID(), x, y, z)) {
            return true;
        }
        String worldName = world.getName();
        int hardFloorY = plugin.getVoidY(worldName);
        boolean smartFillEnabled = plugin.isSmartFillEnabledFor(player);
        SmartFillEngine.ColumnPalette palette = null;

        // IMPROVEMENT: shallow surface structures (PvP arenas, crystal
        // holes, player-built rooms) are exempted entirely - see the
        // matching comment in handleChunkData. Only meaningful in smart-fill
        // mode with a known X/Z; legacy mode and un-positioned packets fall
        // through to the existing logic below unchanged.
        if (smartFillEnabled) {
            palette = smartFill.getCachedPalette(worldName, x >> 4, z >> 4);
            if (smartFill.isExemptSurfaceStructure(palette, x & 15, z & 15, y)) return false;
        }

        if (y <= hardFloorY) {
            // BUGFIX: this was "no exceptions, ever" - that used to be safe
            // because in legacy mode the hard floor was only ever masked
            // while the player's OWN surface-triggered hidden state
            // (fullProtection) was true, so a player actually down at/below
            // the floor never had it applied to themselves. Smart Fill
            // decoupled masking from that state entirely, so without this
            // exception a player legitimately playing near/below void-y
            // would have their own chest/door/redstone sounds silenced with
            // no way to reveal them. Only smart-fill mode needs the
            // proximity/look exception here - legacy mode is unaffected
            // since it never reaches this method while the player is
            // genuinely below the floor.
            if (!smartFillEnabled || !plugin.isSmartFillActiveFor(player)) return true;

            SmartFillReveal hardFloorReveal = plugin.getSmartFillReveal();
            if (hardFloorReveal == null) return true;

            org.bukkit.Location hardFloorLoc = player.getLocation();
            return !hardFloorReveal.isAirRevealed(x, y, z, playerId,
                    hardFloorLoc.getBlockX(), hardFloorLoc.getBlockY(), hardFloorLoc.getBlockZ())
                    && !isClientReal(playerId, x, y, z, world.getMinHeight() >> 4,
                    hardFloorLoc.getBlockX(), hardFloorLoc.getBlockY(), hardFloorLoc.getBlockZ());
        }

        if (!smartFillEnabled) return false; // legacy mode never touches above void-y
        if (!plugin.isSmartFillActiveFor(player)) return false;

        int ceilingY = plugin.getSmartFillCeilingY();
        if (y > ceilingY) {
            // NEW (follow-terrain): above ceiling-y only inside covered columns.
            if (y > SmartFillEngine.maskTop(palette, x & 15, z & 15, ceilingY)) return false;
        }
        // BUGFIX: the block pass never fills open-sky spots, so a sign or
        // chest there is real and its updates must go through.
        if (smartFill.isOpenToSky(palette, x & 15, z & 15, y)) return false;

        SmartFillReveal reveal = plugin.getSmartFillReveal();
        if (reveal == null) return true; // reveal system unavailable, err hidden

        org.bukkit.Location loc = player.getLocation();
        return !reveal.isAirRevealed(x, y, z, playerId,
                loc.getBlockX(), loc.getBlockY(), loc.getBlockZ())
                && !isClientReal(playerId, x, y, z, world.getMinHeight() >> 4,
                loc.getBlockX(), loc.getBlockY(), loc.getBlockZ());
    }

    private boolean cancelIfAtOrBelowVoidY(PacketSendEvent event, Player player, int y) {
        if (!isAtOrBelowVoidY(player, y)) return false;
        event.setCancelled(true);
        return true;
    }

    /**
     * Cancels effects/sounds/particles/entity spawns at or below void-y. In
     * flat mode that only happens while the player's surface protection is
     * on. In Smart Fill mode the player's own revealed surroundings are left
     * alone, matching how hard-floor blocks are handled.
     */
    private boolean cancelIfHiddenHardFloor(PacketSendEvent event, Player player, int x, int y, int z) {
        return cancelIfHiddenHardFloor(event, player, x, y, z, true);
    }

    private boolean cancelIfHiddenHardFloor(PacketSendEvent event, Player player, int x, int y, int z, boolean band) {
        // NEW (terrain protection): sounds, particles and effects on the faked surface.
        // PERF: the cheap per-player gate first, the world only when it passes.
        UUID playerId = player.getUniqueId();
        if (plugin.isTerrainProtected(playerId)
                && plugin.isTerrainHidden(playerId, player.getWorld().getUID(), x, y, z)) {
            event.setCancelled(true);
            return true;
        }
        if (!isAtOrBelowVoidY(player, y)) {
            // BUGFIX: only void-y was checked, so particles, effects and sounds
            // in a hidden cave of the Smart Fill band (glow squid ink, block
            // break particles, mob sounds) still reached the client. Same
            // check as entities there. Entity sounds pass band=false: their
            // position is only the cached spawn spot, and hidden entities'
            // sounds are already dropped by the EntityHider.
            if (!band || !isBandPositionHidden(player, x, y, z)) return false;
            event.setCancelled(true);
            return true;
        }
        if (!plugin.isSmartFillEnabledFor(player)) {
            if (!plugin.isProtectionActive(player)) return false;
            event.setCancelled(true);
            return true;
        }
        return cancelIfShouldHide(event, player, y, x, z);
    }

    private static int[] blockPos(Vector3d pos) {
        return new int[]{ (int) Math.floor(pos.getX()), (int) Math.floor(pos.getY()), (int) Math.floor(pos.getZ()) };
    }

    private boolean cancelIfShouldHide(PacketSendEvent event, Player player, int y, int x, int z) {
        if (!shouldCancelForPosition(player, y, x, z)) return false;
        event.setCancelled(true);
        return true;
    }

    /**
     * Removes a single entity from the Y cache (e.g. on despawn).
     * Can be called from any thread.
     */
    public void removeEntityFromCache(int entityId) {
        entityYCache.remove(entityId);
    }

    // ── Masked-chunk tracking (used to skip no-op chunk refreshes) ─────────

    private void recordMaskedChunk(UUID playerId, int cx, int cz, long bits, int minSection, long[] subMasks) {
        // BUGFIX (flicker): a chunk sent with nothing masked is kept too, so
        // the next send knows all of it is real on the client.
        maskedChunks.computeIfAbsent(playerId, k -> new ConcurrentHashMap<>())
                .put(columnKey(cx, cz), new MaskedChunk(bits, minSection, bits == 0 ? NO_CELLS : subMasks, true));
    }

    private static final long[] NO_CELLS = new long[0];

    /**
     * BUGFIX (flicker): a re-send works the mask out again from where the
     * player is right now, so a chest real only through a short-lived reveal
     * (grace, an old sight sweep, the edge of the near radius) was hidden
     * again, then shown again by the next one. The client already has these
     * blocks real, so they stay real until the chunk unloads or Smart Fill
     * turns off. Any thread.
     */
    private boolean isClientReal(UUID playerId, int x, int y, int z, int minSection, int px, int py, int pz) {
        SmartFillReveal reveal = plugin.getSmartFillReveal();
        if (reveal == null) return false;
        long dx = x - px, dy = y - py, dz = z - pz, far = reveal.getFarOnlyDistance();
        if (dx * dx + dy * dy + dz * dz > far * far) return false;
        Map<Long, MaskedChunk> m = maskedChunks.get(playerId);
        MaskedChunk mc = m != null ? m.get(columnKey(x >> 4, z >> 4)) : null;
        return mc != null && mc.minSection == minSection && mc.isReal((y >> 4) - minSection, x & 15, y & 15, z & 15);
    }

    private void forgetChunk(UUID playerId, int cx, int cz) {
        Map<Long, MaskedChunk> m = maskedChunks.get(playerId);
        if (m != null) m.remove(columnKey(cx, cz));
    }

    /**
     * NEW (1.5.4): a block update at a hidden spot was dropped, so the client
     * may be out of date there. Marking its 4×4×4 cell as masked lets the
     * proximity refresh re-send the chunk once the spot is revealed, so no
     * ghost blocks are left. Records are replaced, never edited in place.
     */
    private void markMaskedCell(UUID playerId, int bx, int by, int bz, int minSection) {
        int idx = Math.min(Math.max((by >> 4) - minSection, 0), 63);
        int bit = ((bx & 15) >> 2) | ((by & 15) >> 2) << 2 | ((bz & 15) >> 2) << 4;
        Map<Long, MaskedChunk> m = maskedChunks.computeIfAbsent(playerId, k -> new ConcurrentHashMap<>());
        long key = columnKey(bx >> 4, bz >> 4);
        MaskedChunk old = m.get(key);
        long[] subs;
        long sections;
        boolean sent = false;
        if (old != null && old.minSection == minSection) {
            if ((old.subMasks.length > idx) && (old.subMasks[idx] & (1L << bit)) != 0) return;
            subs = Arrays.copyOf(old.subMasks, Math.max(old.subMasks.length, idx + 1));
            sections = old.sections;
            sent = old.sent;
        } else {
            subs = new long[idx + 1];
            sections = 0;
        }
        subs[idx] |= 1L << bit;
        m.put(key, new MaskedChunk(sections | (1L << idx), minSection, subs, sent));
    }

    private void rememberFlatMasked(UUID playerId, int cx, int cz) {
        flatMaskedChunks.computeIfAbsent(playerId, k -> ConcurrentHashMap.newKeySet()).add(columnKey(cx, cz));
    }

    private void rememberFlatMasked(UUID playerId, Column column) {
        if (column != null) rememberFlatMasked(playerId, column.getX(), column.getZ());
    }

    private void forgetFlatMasked(UUID playerId, int cx, int cz) {
        Set<Long> s = flatMaskedChunks.get(playerId);
        if (s != null) s.remove(columnKey(cx, cz));
    }

    private void forgetFlatMasked(UUID playerId, Column column) {
        if (column != null) forgetFlatMasked(playerId, column.getX(), column.getZ());
    }

    private void forgetFlatMaskedFromPacket(PacketSendEvent event, UUID playerId) {
        Set<Long> s = flatMaskedChunks.get(playerId);
        if (s == null || s.isEmpty()) return;
        try {
            forgetFlatMasked(playerId, new WrapperPlayServerChunkData(event).getColumn());
        } catch (Exception ignored) {}
    }

    /**
     * Removes and returns the chunks this player's client still has with
     * flat masking in them. Re-sending them while protection is off
     * replaces them with the real blocks; if protection is back on by
     * then, they are simply masked and recorded again.
     */
    public Set<Long> takeFlatMaskedChunks(UUID playerId) {
        Set<Long> s = flatMaskedChunks.get(playerId);
        if (s == null || s.isEmpty()) return Collections.emptySet();
        Set<Long> out = new HashSet<>();
        for (Long k : s) {
            if (s.remove(k)) out.add(k);
        }
        return out;
    }

    /** PERF: true if the client may still have flat-masked chunks. Any thread. */
    public boolean hasFlatMasked(UUID playerId) {
        Set<Long> s = flatMaskedChunks.get(playerId);
        return s != null && !s.isEmpty();
    }

    /**
     * PERF: the global id section.get would report for this raw id (an id
     * PacketEvents doesn't know reads as air, 0). No state copy.
     */
    private static int knownId(int id) {
        if (id == 0) return 0;
        WrappedBlockState s = WrappedBlockState.getByGlobalId(id, false);
        return s != null ? s.getGlobalId() : 0;
    }

    private static long columnKey(int cx, int cz) {
        return ((long) cx << 32) | (cz & 0xFFFFFFFFL);
    }

    /** True if the client was sent this chunk with any Smart Fill blocks still in it. */
    public boolean hasMaskedBlocks(UUID playerId, int cx, int cz) {
        Map<Long, MaskedChunk> m = maskedChunks.get(playerId);
        MaskedChunk mc = m != null ? m.get(columnKey(cx, cz)) : null;
        return mc != null && mc.sections != 0;
    }

    /**
     * IMPROVEMENT: decides whether re-sending this chunk would actually show
     * the player something new: the client must still have fake blocks in it,
     * and one of the masked 4×4×4 sub-cells must be fully revealed now (fill,
     * line of sight, or well inside the sphere where it still applies). The
     * re-send then can't mask that sub-cell again, so this never loops; a
     * smaller reveal means fewer re-sends, not more (each one is a visible
     * reload on Bedrock). Any thread (reads snapshots only).
     */
    public boolean shouldRefreshForReveal(Player player, int cx, int cz, int px, int py, int pz) {
        // PERF: (px, py, pz) is the player's block position, read once by the
        // caller for every column it checks instead of once per column.
        UUID id = player.getUniqueId();
        Map<Long, MaskedChunk> m = maskedChunks.get(id);
        if (m == null) return false;
        MaskedChunk mc = m.get(columnKey(cx, cz));
        if (mc == null) return false;

        SmartFillReveal reveal = plugin.getSmartFillReveal();
        if (reveal == null) return false;

        long farSq = (long) reveal.getFarOnlyDistance() * reveal.getFarOnlyDistance();
        for (int i = 0; i < mc.subMasks.length; i++) {
            if (revealedBits(id, reveal, mc, i, cx, cz, px, py, pz, farSq, true) != 0) return true;
        }
        return false;
    }

    /** The masked sub-cells of section index i that are revealed now; with {@code any}, stops at the first. */
    private static long revealedBits(UUID id, SmartFillReveal reveal, MaskedChunk mc, int i, int cx, int cz,
                                     int px, int py, int pz, long farSq, boolean any) {
        long bits = mc.subMasks[i];
        if (bits == 0) return 0;
        int secY = mc.minSection + i;
        // IMPROVEMENT: a section this far away can only be revealed by the
        // far sight sweep, which works per section. One lookup gives the
        // same answer as checking each of its masked cells.
        long ndx = axisGap(px, cx << 4), ndy = axisGap(py, secY << 4), ndz = axisGap(pz, cz << 4);
        if (ndx * ndx + ndy * ndy + ndz * ndz > farSq) {
            return reveal.isSectionSightRevealed(id, cx, secY, cz) ? bits : 0;
        }
        int sy0 = secY << 2;
        int sx0 = cx << 2, sz0 = cz << 2;
        long out = 0;
        while (bits != 0) {
            int b = Long.numberOfTrailingZeros(bits);
            bits &= bits - 1;
            if (reveal.isSubCellRevealed(id, sx0 + (b & 3), sy0 + ((b >> 2) & 3), sz0 + ((b >> 4) & 3),
                    px, py, pz)) {
                out |= 1L << b;
                if (any) return out;
            }
        }
        return out;
    }

    /**
     * BUGFIX (lagbacks): a full CHUNK_DATA re-send of a chunk the player
     * stands in (or right next to it) makes anticheats like Grim treat that
     * chunk as unloaded until the client answers, and every movement packet
     * until then is set back. So near the player the revealed masked
     * sub-cells are sent as block changes with the real blocks instead, and
     * their record bits are cleared. The packets still go through this
     * listener, so anything hidden by then is dropped and marked again.
     * Returns false if the chunk must be re-sent in full instead.
     * Player's thread; the chunk must be owned by it (Folia).
     */
    public boolean patchRevealedCells(Player player, int cx, int cz, int px, int py, int pz) {
        UUID id = player.getUniqueId();
        Map<Long, MaskedChunk> m = maskedChunks.get(id);
        MaskedChunk mc = m != null ? m.get(columnKey(cx, cz)) : null;
        SmartFillReveal reveal = plugin.getSmartFillReveal();
        if (mc == null || reveal == null) return false;
        World world = player.getWorld();
        // Index 63 covers every section above it, so the cells can't be told apart there.
        if (mc.subMasks.length >= 64 || mc.minSection != world.getMinHeight() >> 4
                || !PlatformUtil.isOwnedByCurrentRegion(world, cx, cz) || !world.isChunkLoaded(cx, cz)) return false;

        long farSq = (long) reveal.getFarOnlyDistance() * reveal.getFarOnlyDistance();
        int voidY = plugin.getVoidY(world.getName());
        long[] done = new long[mc.subMasks.length];
        List<int[]> blocks = new ArrayList<>();
        Map<BlockData, Integer> ids = new HashMap<>();
        // No way to send a block entity here: a full re-send keeps signs and banners right.
        Set<Long> tiles = null;
        if (!BlockEntityResender.isAvailable(player, world)) {
            tiles = new HashSet<>();
            for (org.bukkit.block.BlockState t : world.getChunkAt(cx, cz).getTileEntities()) {
                tiles.add(((long) (t.getX() & 15) << 40) | ((long) (t.getZ() & 15) << 32) | (t.getY() & 0xFFFFFFFFL));
            }
        }
        try {
            for (int i = 0; i < done.length; i++) {
                long bits = revealedBits(id, reveal, mc, i, cx, cz, px, py, pz, farSq, false);
                done[i] = bits;
                int baseY = (mc.minSection + i) << 4;
                for (long c = bits; c != 0; c &= c - 1) {
                    int b = Long.numberOfTrailingZeros(c);
                    int x0 = (cx << 4) | ((b & 3) << 2), y0 = baseY + (((b >> 2) & 3) << 2), z0 = (cz << 4) | (((b >> 4) & 3) << 2);
                    for (int y = y0; y < y0 + 4; y++) {
                        for (int z = z0; z < z0 + 4; z++) {
                            for (int x = x0; x < x0 + 4; x++) {
                                if (tiles != null && tiles.contains(((long) (x & 15) << 40) | ((long) (z & 15) << 32)
                                        | (y & 0xFFFFFFFFL))) return false;
                                BlockData data = world.getBlockData(x, y, z);
                                Integer gid = ids.get(data);
                                if (gid == null) {
                                    WrappedBlockState s = SpigotConversionUtil.fromBukkitBlockData(data);
                                    // PacketEvents reads a state it doesn't know as air.
                                    if (s.getType().isAir() && !data.getMaterial().isAir()) return false;
                                    gid = s.getGlobalId();
                                    ids.put(data, gid);
                                }
                                // Never replaced in the band, so the client already has it.
                                if (y > voidY && SmartFillEngine.isSafeTerrainId(gid)) continue;
                                blocks.add(new int[]{ x, y, z, gid });
                            }
                        }
                    }
                }
            }
        } catch (Exception e) {
            plugin.dbg("Smart Fill reveal patch failed for " + player.getName() + ": " + e.getMessage());
            return false;
        }

        // A newer send replaced the record meanwhile: keep it, the next check sees it.
        m.computeIfPresent(columnKey(cx, cz), (k, cur) -> {
            if (cur != mc) return cur;
            long[] subs = cur.subMasks.clone();
            long sections = 0;
            for (int i = 0; i < subs.length; i++) {
                if (i < done.length) subs[i] &= ~done[i];
                if (subs[i] != 0) sections |= 1L << Math.min(i, 63);
            }
            return new MaskedChunk(sections, cur.minSection, subs, cur.sent);
        });
        if (blocks.isEmpty()) return true;
        int packets = AntiXrayReveal.send(plugin, player, blocks);
        if (plugin.isDebug()) plugin.dbg("Smart Fill reveal patched chunk " + cx + "," + cz + " for " + player.getName()
                + " (" + blocks.size() + " blocks, " + packets + " packets)");
        return true;
    }

    /** Distance from p to the 16-block span starting at lo (0 inside). */
    private static long axisGap(int p, int lo) {
        if (p < lo) return lo - p;
        if (p > lo + 15) return p - (lo + 15);
        return 0;
    }

    /** Drops all per-player tracking (call on quit). */
    public void cleanupPlayer(UUID id) {
        maskedChunks.remove(id);
        flatMaskedChunks.remove(id);
    }

    /** NEW: Smart Fill palette cache (follow-terrain lookups from the reveal side). */
    SmartFillEngine getSmartFill() { return smartFill; }

    /** Masked-chunk records only; used when Smart Fill turns off for a player. */
    public void clearMaskedChunks(UUID id) {
        maskedChunks.remove(id);
    }


    /**
     * NEW: the hidden-zone half of the EntityHider decision (void-y floor /
     * Smart Fill band). True if a block at this position is not real for the
     * player right now, so an entity there must not be shown however clear
     * the line of sight is. Netty-safe (cached state only) and safe on the
     * player's thread.
     */
    public boolean isEntityPositionHidden(Player player, int x, int y, int z) {
        World world = player.getWorld();
        if (world == null || !plugin.isWorldProtected(world.getName())) return false;
        // NEW (terrain protection): mobs, items and players on the faked surface.
        if (plugin.isTerrainHidden(player.getUniqueId(), world.getUID(), x, y, z)) return true;
        if (!plugin.isProtectionActive(player) && !plugin.isSmartFillActiveFor(player)) return false;
        if (isAtOrBelowVoidY(player, y)) {
            if (!plugin.isSmartFillEnabledFor(player)) return plugin.isProtectionActive(player);
            return shouldCancelForPosition(player, y, x, z);
        }
        return isBandPositionHidden(player, x, y, z);
    }

    /**
     * BUGFIX: entities were only hidden at or below void-y, but Smart Fill
     * also fills caves from void-y up to ceiling-y. A bat in one of those
     * filled caves was sent anyway and flew around inside the fake stone.
     * Same rules as the block fill in handleChunkData (surface structures,
     * open sky, reveal). With no palette for the column yet, nothing there
     * was filled, so the entity stays visible.
     */
    private boolean isBandPositionHidden(Player player, int x, int y, int z) {
        if (!plugin.isSmartFillEnabledFor(player) || !plugin.isSmartFillActiveFor(player)) return false;
        String worldName = player.getWorld().getName();
        SmartFillEngine.ColumnPalette palette = smartFill.getCachedPalette(worldName, x >> 4, z >> 4);
        if (palette == null) return false;
        int top = SmartFillEngine.maskTop(palette, x & 15, z & 15,
                Math.max(plugin.getVoidY(worldName), plugin.getSmartFillCeilingY()));
        if (y > top) return false;
        if (smartFill.isExemptSurfaceStructure(palette, x & 15, z & 15, y)) return false;
        if (smartFill.isOpenToSky(palette, x & 15, z & 15, y)) return false;
        SmartFillReveal reveal = plugin.getSmartFillReveal();
        if (reveal == null) return false;
        org.bukkit.Location loc = player.getLocation();
        return !reveal.isAirRevealed(x, y, z, player.getUniqueId(),
                loc.getBlockX(), loc.getBlockY(), loc.getBlockZ());
    }

    /**
     * Clears the entire entity Y cache. Call on plugin disable or reload.
     */
    public void clearEntityCache() {
        entityYCache.clear();
        smartFill.clearAll();
    }

    /**
     * Returns the current size of the entity Y cache (for debug/stats).
     */
    public int getEntityCacheSize() {
        return entityYCache.size();
    }

    /**
     * Returns the total number of cached Smart Fill palettes across all worlds.
     */
    public int getSmartFillCacheSize() {
        return smartFill.getCacheSize();
    }
}
