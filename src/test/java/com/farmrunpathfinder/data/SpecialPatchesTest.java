package com.farmrunpathfinder.data;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import com.farmrunpathfinder.data.travel.TravelTimes;
import com.farmrunpathfinder.run.StepAdvisor;
import com.farmrunpathfinder.settings.Compost;
import com.farmrunpathfinder.tracking.FarmingTick;
import com.farmrunpathfinder.tracking.PatchPrediction;
import com.farmrunpathfinder.tracking.PatchPredictor;
import com.farmrunpathfinder.tracking.PatchRecord;
import com.farmrunpathfinder.tracking.PatchStatusText;
import net.runelite.api.gameval.ItemID;
import org.junit.Test;

public class SpecialPatchesTest
{
	private static void decodes(PatchType type, int value, Crop crop, PatchState state, int stage)
	{
		assertEquals(type + " " + value, new DecodedPatch(crop, state, stage), PatchStateDecoder.decode(type, value));
	}

	private static PatchPrediction live(Patch patch, Crop crop, PatchState state, int stage)
	{
		return new PatchPrediction(patch, crop, state, stage, 7, 0, 0, 0, PatchPrediction.Source.THIS_PLUGIN);
	}

	@Test
	public void belladonnaGrowsThenIsPicked()
	{
		decodes(PatchType.BELLADONNA, 3, null, PatchState.EMPTY, 0);
		decodes(PatchType.BELLADONNA, 4, Crop.BELLADONNA, PatchState.GROWING, 0);
		decodes(PatchType.BELLADONNA, 7, Crop.BELLADONNA, PatchState.GROWING, 3);
		decodes(PatchType.BELLADONNA, 8, Crop.BELLADONNA, PatchState.HARVESTABLE, 0);
		decodes(PatchType.BELLADONNA, 9, Crop.BELLADONNA, PatchState.DISEASED, 1);
		decodes(PatchType.BELLADONNA, 12, Crop.BELLADONNA, PatchState.DEAD, 1);
		assertFalse(PatchType.BELLADONNA.isProtectable());
		assertFalse(PatchType.BELLADONNA.needsHealthCheck());
		assertTrue(PatchType.BELLADONNA.isCured());
		assertEquals(320, Crop.BELLADONNA.getGrowthMinutes());
		assertTrue(Crop.BELLADONNA.isSeed());
		assertFalse(Crop.BELLADONNA.hasPayment());
	}

	@Test
	public void mushroomIsPickedSixTimes()
	{
		decodes(PatchType.MUSHROOM, 4, Crop.MUSHROOM, PatchState.GROWING, 0);
		decodes(PatchType.MUSHROOM, 9, Crop.MUSHROOM, PatchState.GROWING, 5);
		decodes(PatchType.MUSHROOM, 10, Crop.MUSHROOM, PatchState.HARVESTABLE, 0);
		decodes(PatchType.MUSHROOM, 15, Crop.MUSHROOM, PatchState.HARVESTABLE, 5);
		decodes(PatchType.MUSHROOM, 16, Crop.MUSHROOM, PatchState.DISEASED, 1);
		decodes(PatchType.MUSHROOM, 21, Crop.MUSHROOM, PatchState.DEAD, 1);
		assertEquals(240, Crop.MUSHROOM.getGrowthMinutes());
	}

	@Test
	public void cactusIsCheckedThenPickedThenCleared()
	{
		decodes(PatchType.CACTUS, 8, Crop.CACTUS, PatchState.GROWING, 0);
		decodes(PatchType.CACTUS, 14, Crop.CACTUS, PatchState.GROWING, 6);
		decodes(PatchType.CACTUS, 31, Crop.CACTUS, PatchState.CHECK_HEALTH, 7);
		decodes(PatchType.CACTUS, 15, Crop.CACTUS, PatchState.HARVESTABLE, 3);
		decodes(PatchType.CACTUS, 18, Crop.CACTUS, PatchState.HARVESTABLE, 0);
		decodes(PatchType.CACTUS, 19, Crop.CACTUS, PatchState.DISEASED, 1);
		decodes(PatchType.CACTUS, 25, Crop.CACTUS, PatchState.DEAD, 1);
		decodes(PatchType.CACTUS, 39, Crop.POTATO_CACTUS, PatchState.HARVESTABLE, 6);
		decodes(PatchType.CACTUS, 45, Crop.POTATO_CACTUS, PatchState.HARVESTABLE, 0);
		decodes(PatchType.CACTUS, 58, Crop.POTATO_CACTUS, PatchState.CHECK_HEALTH, 7);
		assertTrue(PatchType.CACTUS.isProtectable());
		assertFalse(PatchType.CACTUS.isHealthChecked());
		assertTrue(PatchType.CACTUS.needsHealthCheck());
		assertTrue(PatchType.CACTUS.harvestsBeforeClear());
		assertTrue(PatchType.CACTUS.isCured());
		assertTrue(Crop.CACTUS.isSeed());
		assertEquals(560, Crop.CACTUS.getGrowthMinutes());
		assertEquals(70, Crop.POTATO_CACTUS.getGrowthMinutes());
		assertEquals(6, Crop.CACTUS.getPaymentQuantity());
		assertEquals(ItemID.CADAVABERRIES, Crop.CACTUS.getPaymentItemId());
		assertEquals(8, Crop.POTATO_CACTUS.getPaymentQuantity());
		assertEquals(ItemID.SNAPE_GRASS, Crop.POTATO_CACTUS.getPaymentItemId());
		assertEquals(20, Crop.CACTUS.getRegrowMinutes());
		assertEquals(4, Crop.CACTUS.getHarvestLives());
		assertEquals(5, Crop.POTATO_CACTUS.getRegrowMinutes());
		assertEquals(7, Crop.POTATO_CACTUS.getHarvestLives());
	}

	@Test
	public void grownCactusNeedsCheckHealth()
	{
		final long t0 = 160L * 60 * 10_000_000;
		final PatchPrediction growing = PatchPredictor.predict(Patch.AL_KHARID_CACTUS, new PatchRecord(8, t0), 0,
			PatchPrediction.Source.THIS_PLUGIN, t0 + 559 * 60, FarmingTick.UNKNOWN, false);
		assertEquals(PatchState.GROWING, growing.getState());
		final PatchPrediction grown = PatchPredictor.predict(Patch.AL_KHARID_CACTUS, new PatchRecord(8, t0), 0,
			PatchPrediction.Source.THIS_PLUGIN, t0 + 560 * 60, FarmingTick.UNKNOWN, false);
		assertEquals(PatchState.CHECK_HEALTH, grown.getState());
		final PatchPrediction empty = PatchPredictor.predict(Patch.AL_KHARID_CACTUS, new PatchRecord(18, t0), 0,
			PatchPrediction.Source.THIS_PLUGIN, t0 + 200 * 60, FarmingTick.UNKNOWN, false);
		assertEquals(PatchState.HARVESTABLE, empty.getState());
		assertEquals(0, empty.getStage());
	}

	@Test
	public void cactusAdvicePicksThenClears()
	{
		final Patch p = Patch.AL_KHARID_CACTUS;
		final StepAdvisor.PatchGoal goal = new StepAdvisor.PatchGoal(p, Crop.CACTUS, "Cactus seed", Compost.ULTRACOMPOST,
			true, "6 x Cadava berries (noted is fine)", false, false, false, true, false);
		assertEquals(StepAdvisor.Action.CHECK_HEALTH,
			StepAdvisor.advise(goal, live(p, Crop.CACTUS, PatchState.CHECK_HEALTH, 7)).getAction());
		assertEquals("Check the health of the cactus (replanting: Cactus seed)",
			StepAdvisor.advise(goal, live(p, Crop.CACTUS, PatchState.CHECK_HEALTH, 7)).getText());
		assertEquals(StepAdvisor.Action.PICK,
			StepAdvisor.advise(goal, live(p, Crop.CACTUS, PatchState.HARVESTABLE, 3)).getAction());
		final StepAdvisor.PatchGoal skipFruit = new StepAdvisor.PatchGoal(p, Crop.CACTUS, "Cactus seed", Compost.ULTRACOMPOST,
			true, "6 x Cadava berries (noted is fine)", false, false, false, true, true);
		assertEquals(StepAdvisor.Action.PICK,
			StepAdvisor.advise(skipFruit, live(p, Crop.CACTUS, PatchState.HARVESTABLE, 3)).getAction());
		assertEquals(StepAdvisor.Action.CLEAR_DEAD,
			StepAdvisor.advise(goal, live(p, Crop.CACTUS, PatchState.HARVESTABLE, 0)).getAction());
		assertEquals("Cactus: check health of cactus, pick, clear and plant cactus",
			StepAdvisor.objectives(p, live(p, Crop.CACTUS, PatchState.CHECK_HEALTH, 7), Crop.CACTUS));
		assertEquals("Cactus: pick cactus, clear and plant cactus",
			StepAdvisor.objectives(p, live(p, Crop.CACTUS, PatchState.HARVESTABLE, 3), Crop.CACTUS));
		assertEquals(StepAdvisor.Action.CURE,
			StepAdvisor.advise(goal, live(p, Crop.CACTUS, PatchState.DISEASED, 1)).getAction());
		assertEquals("Cactus - 3 left", PatchStatusText.describe(
			live(p, Crop.CACTUS, PatchState.HARVESTABLE, 3), 0));
		assertEquals("Cactus - ready to clear", PatchStatusText.describe(
			live(p, Crop.CACTUS, PatchState.HARVESTABLE, 0), 0));
	}

	@Test
	public void everySpecialTeleportIsMeasured()
	{
		assertEquals(Integer.valueOf(45), TravelTimes.tiles(com.farmrunpathfinder.data.travel.TravelMethod.DRAYNOR_MANOR_TELEPORT_PATCH));
		assertEquals(Integer.valueOf(43), TravelTimes.tiles(com.farmrunpathfinder.data.travel.TravelMethod.FAIRY_RING_AIS_AUBURNVALE));
		assertEquals(Integer.valueOf(2), TravelTimes.tiles(com.farmrunpathfinder.data.travel.TravelMethod.FAIRY_RING_CKS));
		assertEquals(Integer.valueOf(32), TravelTimes.tiles(com.farmrunpathfinder.data.travel.TravelMethod.RING_OF_DUELING_EMIRS_ARENA));
		assertEquals(Integer.valueOf(44), TravelTimes.walkTiles(Location.DRAYNOR_MANOR, Location.FALADOR_FARM, 1));
	}

	@Test
	public void leatherGlovesAreRecognised()
	{
		boolean found = false;
		for (int id : SupplyItems.NIGHTSHADE_GLOVES)
		{
			found |= id == ItemID.LEATHER_GLOVES;
		}
		assertTrue(found);
	}
}
