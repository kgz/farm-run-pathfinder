package com.farmrunpathfinder.supply;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import com.farmrunpathfinder.data.Crop;
import com.farmrunpathfinder.data.Location;
import com.farmrunpathfinder.data.Patch;
import com.farmrunpathfinder.data.PatchState;
import com.farmrunpathfinder.data.PatchType;
import com.farmrunpathfinder.data.travel.TravelMethod;
import com.farmrunpathfinder.route.Departure;
import com.farmrunpathfinder.route.Route;
import com.farmrunpathfinder.route.RouteStop;
import com.farmrunpathfinder.settings.RouteMode;
import com.farmrunpathfinder.tracking.PatchPrediction;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import org.junit.Test;

public class HarvestSlotsTest
{
	private static final Function<Patch, PatchPrediction> NEVER_SEEN = p -> null;

	private static Route route(Location... locations)
	{
		final List<RouteStop> stops = new java.util.ArrayList<>();
		for (Location location : locations)
		{
			stops.add(new RouteStop(location, TravelMethod.LUMBRIDGE_TELEPORT, Departure.DIRECT, 10, false));
		}
		return new Route(stops, RouteMode.AUTOPILOT, 0, 0);
	}

	private static PatchPrediction grown(Patch patch, Crop crop)
	{
		return new PatchPrediction(patch, crop, PatchState.CHECK_HEALTH, 0, crop.getStages() - 1, 0, 0, 0,
			PatchPrediction.Source.THIS_PLUGIN);
	}

	private static PatchPrediction harvestable(Patch patch, Crop crop, int lives)
	{
		return new PatchPrediction(patch, crop, PatchState.HARVESTABLE, lives, crop.getStages() - 1, 0, 0, 0,
			PatchPrediction.Source.THIS_PLUGIN);
	}

	@Test
	public void treesBeforeCactusFreeSaplingSlots()
	{
		final List<Patch> patches = Arrays.asList(Patch.LUMBRIDGE_TREE, Patch.VARROCK_TREE, Patch.FALADOR_TREE,
			Patch.TAVERLEY_TREE, Patch.GNOME_STRONGHOLD_TREE, Patch.FARMING_GUILD_TREE, Patch.AL_KHARID_CACTUS);
		final Map<Patch, Crop> plantings = new EnumMap<>(Patch.class);
		for (Patch patch : patches)
		{
			if (patch.getType().isHealthChecked())
			{
				plantings.put(patch, Crop.MAGIC);
			}
		}
		plantings.put(Patch.AL_KHARID_CACTUS, Crop.CACTUS);
		final Function<Patch, PatchPrediction> live = p -> p.getType() == PatchType.TREE
			? grown(p, Crop.MAGIC) : harvestable(p, Crop.CACTUS, 3);
		final Route order = route(Location.LUMBRIDGE, Location.VARROCK, Location.FALADOR_PARK, Location.TAVERLEY,
			Location.GNOME_STRONGHOLD, Location.FARMING_GUILD, Location.AL_KHARID);
		// 22 supply slots including 6 saplings; after the trees, 6 free slots cover the cactus harvest
		assertEquals(22, HarvestSlots.peak(22, order, patches, live, plantings, Holdings.EMPTY));
	}

	@Test
	public void cactusFirstNeedsHarvestSlotsAtTheStart()
	{
		final List<Patch> patches = Arrays.asList(Patch.AL_KHARID_CACTUS, Patch.LUMBRIDGE_TREE, Patch.VARROCK_TREE,
			Patch.FALADOR_TREE, Patch.TAVERLEY_TREE, Patch.GNOME_STRONGHOLD_TREE, Patch.FARMING_GUILD_TREE);
		final Map<Patch, Crop> plantings = new EnumMap<>(Patch.class);
		plantings.put(Patch.AL_KHARID_CACTUS, Crop.CACTUS);
		for (Patch patch : patches)
		{
			if (patch.getType().isHealthChecked())
			{
				plantings.put(patch, Crop.MAGIC);
			}
		}
		final Function<Patch, PatchPrediction> live = p -> p == Patch.AL_KHARID_CACTUS
			? harvestable(p, Crop.CACTUS, 3) : grown(p, Crop.MAGIC);
		final Route order = route(Location.AL_KHARID, Location.LUMBRIDGE, Location.VARROCK, Location.FALADOR_PARK,
			Location.TAVERLEY, Location.GNOME_STRONGHOLD, Location.FARMING_GUILD);
		assertEquals(28, HarvestSlots.peak(22, order, patches, live, plantings, Holdings.EMPTY));
	}

	@Test
	public void herbsNeedSlotsWithoutASack()
	{
		assertEquals(SupplyCalculator.HERBS_PER_PATCH,
			HarvestSlots.harvestTake(Patch.CATHERBY_HERB, null, false));
		assertEquals(0, HarvestSlots.harvestTake(Patch.CATHERBY_HERB, null, true));
	}

	@Test
	public void mushroomsReserveAFewSlots()
	{
		assertEquals(HarvestSlots.MUSHROOMS_PER_PATCH, HarvestSlots.harvestTake(Patch.CANIFIS_MUSHROOM, null, false));
		assertEquals(HarvestSlots.CACTUS_PER_PATCH, HarvestSlots.harvestTake(Patch.AL_KHARID_CACTUS, null, false));
		assertTrue(HarvestSlots.harvestsNow(Patch.AL_KHARID_CACTUS, harvestable(Patch.AL_KHARID_CACTUS, Crop.CACTUS, 3)));
	}

	@Test
	public void neverSeenPatchesAreTreatedAsDueHarvests()
	{
		final List<Patch> patches = Collections.singletonList(Patch.CATHERBY_HERB);
		assertEquals(8 + SupplyCalculator.HERBS_PER_PATCH, HarvestSlots.peak(8, route(Location.CATHERBY), patches,
			NEVER_SEEN, Collections.emptyMap(), Holdings.EMPTY));
	}

	@Test
	public void skippingFruitDoesNotReserveFruitSlots()
	{
		final PatchPrediction fruit = harvestable(Patch.CATHERBY_FRUIT_TREE, Crop.PALM, 6);
		assertEquals(6, HarvestSlots.harvestTake(Patch.CATHERBY_FRUIT_TREE, fruit, false));
		assertEquals(0, HarvestSlots.harvestTake(Patch.CATHERBY_FRUIT_TREE, fruit, false, true));
		assertEquals(SupplyCalculator.FRUIT_PER_TREE,
			HarvestSlots.harvestTake(Patch.CATHERBY_FRUIT_TREE, grown(Patch.CATHERBY_FRUIT_TREE, Crop.PALM), false));
		assertEquals(0, HarvestSlots.harvestTake(Patch.CATHERBY_FRUIT_TREE,
			grown(Patch.CATHERBY_FRUIT_TREE, Crop.PALM), false, true));
		final PatchPrediction calquat = harvestable(Patch.TAI_BWO_WANNAI_CALQUAT, Crop.CALQUAT, 6);
		assertEquals(0, HarvestSlots.harvestTake(Patch.TAI_BWO_WANNAI_CALQUAT, calquat, false, true));
		final PatchPrediction bark = harvestable(Patch.FARMING_GUILD_CELASTRUS, Crop.CELASTRUS, 3);
		assertEquals(3, HarvestSlots.harvestTake(Patch.FARMING_GUILD_CELASTRUS, bark, false, true));
		assertEquals(HarvestSlots.CACTUS_PER_PATCH,
			HarvestSlots.harvestTake(Patch.AL_KHARID_CACTUS, harvestable(Patch.AL_KHARID_CACTUS, Crop.CACTUS, 3), false, true));
	}
}
