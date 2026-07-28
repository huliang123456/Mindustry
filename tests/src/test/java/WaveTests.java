import arc.math.*;
import arc.struct.*;
import mindustry.content.*;
import mindustry.game.*;
import mindustry.type.*;
import org.junit.jupiter.api.*;

import static mindustry.Vars.*;
import static org.junit.jupiter.api.Assertions.*;

/** Tests for wave spawning data: {@link SpawnGroup} and {@link Waves}. */
public class WaveTests{

    @BeforeAll
    static void launchApplication(){
        ApplicationTests.launchApplication();
    }

    @Test
    void spawnedRespectsBeginEndAndSpacing(){
        SpawnGroup group = new SpawnGroup(UnitTypes.dagger);
        group.begin = 2;
        group.end = 8;
        group.spacing = 3;

        assertEquals(0, group.getSpawned(1));
        assertEquals(1, group.getSpawned(2));
        assertEquals(0, group.getSpawned(3));
        assertEquals(0, group.getSpawned(4));
        assertEquals(1, group.getSpawned(5));
        assertEquals(1, group.getSpawned(8));
        assertEquals(0, group.getSpawned(11));
    }

    @Test
    void spawnedScalesAndClamps(){
        SpawnGroup group = new SpawnGroup(UnitTypes.dagger);
        group.unitAmount = 2;
        group.unitScaling = 2f;
        group.max = 4;

        assertEquals(2, group.getSpawned(0));
        assertEquals(2, group.getSpawned(1));
        assertEquals(3, group.getSpawned(2));
        assertEquals(4, group.getSpawned(6));
        //capped at max
        assertEquals(4, group.getSpawned(100));
    }

    @Test
    void zeroSpacingIsCorrected(){
        SpawnGroup group = new SpawnGroup(UnitTypes.dagger);
        group.spacing = 0;

        assertEquals(1, group.getSpawned(3));
        assertEquals(1, group.spacing);
    }

    @Test
    void shieldScaling(){
        SpawnGroup group = new SpawnGroup(UnitTypes.dagger);
        group.begin = 5;
        group.shields = 10f;
        group.shieldScaling = 20f;

        assertEquals(10f, group.getShield(5));
        assertEquals(50f, group.getShield(7));
        //shields never go negative
        assertEquals(0f, group.getShield(0));
    }

    @Test
    void spawnPositionFilter(){
        SpawnGroup group = new SpawnGroup(UnitTypes.dagger);

        assertTrue(group.canSpawn(0));
        assertTrue(group.canSpawn(12));

        group.spawn = 12;
        assertTrue(group.canSpawn(12));
        assertFalse(group.canSpawn(13));
    }

    @Test
    void copyEqualsAndHash(){
        SpawnGroup group = new SpawnGroup(UnitTypes.crawler);
        group.begin = 3;
        group.effect = StatusEffects.boss;
        group.items = new ItemStack(Items.copper, 10);

        SpawnGroup copy = group.copy();

        assertNotSame(group, copy);
        assertEquals(group, copy);
        assertEquals(group.hashCode(), copy.hashCode());

        copy.begin = 4;
        assertNotEquals(group, copy);
    }

    @Test
    void jsonRoundTrip(){
        SpawnGroup group = new SpawnGroup(UnitTypes.nova);
        group.begin = 4;
        group.end = 20;
        group.spacing = 2;
        group.max = 12;
        group.unitScaling = 3f;
        group.shields = 30f;
        group.shieldScaling = 5f;
        group.unitAmount = 3;
        group.spawn = 55;
        group.effect = StatusEffects.overdrive;
        group.items = new ItemStack(Items.graphite, 20);
        group.team = Team.crux;
        group.payloads = Seq.with(UnitTypes.flare);

        Seq<SpawnGroup> read = maps.readWaves(maps.writeWaves(Seq.with(group)));

        assertEquals(1, read.size);
        SpawnGroup other = read.first();

        assertEquals(group, other);
        assertEquals(group.spawn, other.spawn);
        assertEquals(group.team, other.team);
        assertEquals(group.payloads, other.payloads);
    }

    @Test
    void unknownUnitFallsBackToDagger(){
        Seq<SpawnGroup> read = maps.readWaves("[{type: definitelyNotAUnit}]");

        assertEquals(1, read.size);
        assertEquals(UnitTypes.dagger, read.first().type);
    }

    @Test
    void emptyWavesRead(){
        assertNull(maps.readWaves(null));
        assertEquals(0, maps.readWaves("[]").size);
    }

    @Test
    void generatedWavesAreValid(){
        Seq<SpawnGroup> groups = Waves.generate(1f, new Rand(1234), false);

        assertTrue(groups.size > 0, "Wave generation must produce spawn groups.");

        for(SpawnGroup group : groups){
            assertNotNull(group.type, "Every generated group needs a unit type.");
            assertFalse(group.type.internal, "Internal units must not be spawned in waves.");
            assertTrue(group.spacing >= 1, "Spacing must be positive: " + group);
            assertTrue(group.unitAmount >= 0, "Unit amount cannot be negative: " + group);
            assertTrue(group.begin <= group.end, "Group cannot end before it begins: " + group);
        }

        boolean anySpawn = false;
        for(int wave = 1; wave <= 100 && !anySpawn; wave++){
            for(SpawnGroup group : groups){
                if(group.getSpawned(wave) > 0){
                    anySpawn = true;
                    break;
                }
            }
        }
        assertTrue(anySpawn, "Generated waves must spawn at least one unit in the first 100 waves.");
    }

    @Test
    void generationIsDeterministic(){
        assertEquals(
            maps.writeWaves(Waves.generate(0.7f, new Rand(42), false)),
            maps.writeWaves(Waves.generate(0.7f, new Rand(42), false))
        );
    }

    @Test
    void airOnlyWavesAreFlying(){
        for(SpawnGroup group : Waves.generate(1f, new Rand(7), false, true, false)){
            assertTrue(group.type.flying, "Air-only waves must not contain ground units: " + group.type);
        }
    }
}
