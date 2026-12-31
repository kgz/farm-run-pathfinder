package com.farmrunpathfinder.data;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import com.farmrunpathfinder.route.RunSelector;
import com.farmrunpathfinder.run.StepAdvisor;
import com.farmrunpathfinder.settings.Compost;
import com.farmrunpathfinder.settings.RunConfig;
import com.farmrunpathfinder.tracking.PatchPrediction;
import java.util.Arrays;
import org.junit.Test;

public class HesporiAnimaTest
{
	private static void decodes(PatchType type, int value, Crop crop, PatchState state, int stage)
	{
		assertEquals(type + " " + value, new DecodedPatch(crop, state, stage), PatchStateDecoder.decode(type, value));
	}

	private static PatchPrediction live(Patch patch, Crop crop, PatchState state)
	{
		return new PatchPrediction(patch, crop, state, 0, 4, 0, 0, 0, PatchPrediction.Source.THIS_PLUGIN);
	}

	@Test
	public void hesporiGrowsThenIsHarvestable()
	{
		decodes(PatchType.HESPORI, 3, null, PatchState.EMPTY, 0);
		decodes(PatchType.HESPORI, 4, Crop.HESPORI, PatchState.GROWING, 0);
		decodes(PatchType.HESPORI, 6, Crop.HESPORI, PatchState.GROWING, 2);
		decodes(PatchType.HESPORI, 7, Crop.HESPORI, PatchState.HARVESTABLE, 0);
		decodes(PatchType.HESPORI, 8, Crop.HESPORI, PatchState.HARVESTABLE, 1);
		assertEquals(1920, Crop.HESPORI.getGrowthMinutes());
		assertTrue(Crop.HESPORI.isSeed());
		assertFalse(PatchType.HESPORI.isProtectable());
		assertTrue(Patch.FARMING_GUILD_HESPORI.isAlwaysDiseaseFree());
	}

	@Test
	public void animaLastStageIsDead()
	{
		decodes(PatchType.ANIMA, 3, null, PatchState.EMPTY, 0);
		decodes(PatchType.ANIMA, 8, Crop.ATTAS, PatchState.GROWING, 0);
		decodes(PatchType.ANIMA, 15, Crop.ATTAS, PatchState.GROWING, 7);
		decodes(PatchType.ANIMA, 16, Crop.ATTAS, PatchState.DEAD, 8);
		decodes(PatchType.ANIMA, 25, Crop.IASOR, PatchState.DEAD, 8);
		decodes(PatchType.ANIMA, 34, Crop.KRONOS, PatchState.DEAD, 8);
		assertEquals(5120, Crop.ATTAS.getGrowthMinutes());
		assertFalse(RunSelector.isDue(live(Patch.FARMING_GUILD_ANIMA, Crop.ATTAS, PatchState.GROWING)));
		assertTrue(RunSelector.isDue(live(Patch.FARMING_GUILD_ANIMA, Crop.ATTAS, PatchState.DEAD)));
		assertTrue(RunSelector.isDue(live(Patch.FARMING_GUILD_HESPORI, Crop.HESPORI, PatchState.HARVESTABLE)));
	}

	@Test
	public void hesporiHarvestableAsksToKill()
	{
		final Patch p = Patch.FARMING_GUILD_HESPORI;
		final StepAdvisor.PatchGoal goal = new StepAdvisor.PatchGoal(p, Crop.HESPORI, "Hespori seed", Compost.NONE,
			false, "", false, false, false, true, false);
		assertEquals(StepAdvisor.Action.KILL,
			StepAdvisor.advise(goal, live(p, Crop.HESPORI, PatchState.HARVESTABLE)).getAction());
		assertEquals("Hespori: kill the Hespori, harvest and plant hespori",
			StepAdvisor.objectives(p, live(p, Crop.HESPORI, PatchState.HARVESTABLE), Crop.HESPORI));
	}

	@Test
	public void animaPriorityPlantsTheFirstOwnedSeed()
	{
		final RunConfig config = new RunConfig().sanitise();
		assertEquals(Arrays.asList(Crop.ATTAS, Crop.KRONOS, Crop.IASOR), config.cropChoices(PatchType.ANIMA, 99));
		config.setAnimaPriority(Arrays.asList(Crop.KRONOS, Crop.IASOR, Crop.ATTAS));
		config.sanitise();
		assertEquals(Crop.KRONOS, config.cropFor(PatchType.ANIMA, 99));
		assertEquals(Arrays.asList(Crop.KRONOS, Crop.IASOR, Crop.ATTAS), config.cropChoices(PatchType.ANIMA, 99));
	}
}
