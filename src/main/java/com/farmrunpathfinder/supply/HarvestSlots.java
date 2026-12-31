package com.farmrunpathfinder.supply;

import com.farmrunpathfinder.data.Crop;
import com.farmrunpathfinder.data.Location;
import com.farmrunpathfinder.data.Patch;
import com.farmrunpathfinder.data.PatchState;
import com.farmrunpathfinder.data.PatchType;
import com.farmrunpathfinder.data.SupplyItems;
import com.farmrunpathfinder.route.Route;
import com.farmrunpathfinder.route.RouteStop;
import com.farmrunpathfinder.tracking.PatchPrediction;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/**
 * Inventory slots along a run: supplies are used up as patches are planted, and each harvest needs free slots
 * at that moment. Produce is noted afterwards, so later patches see the freed sapling slots.
 */
public final class HarvestSlots
{
	public static final int CACTUS_PER_PATCH = 6;
	public static final int MUSHROOMS_PER_PATCH = 3;
	public static final int CELASTRUS_BARK = 3;

	private HarvestSlots()
	{
	}

	/**
	 * Peak occupancy: starting supplies, plus the harvest that needs the most free slots after earlier
	 * saplings on the route have been planted.
	 */
	public static int peak(int startSlots, Route route, List<Patch> patches,
		Function<Patch, PatchPrediction> predictions, Map<Patch, Crop> plantings, Holdings holdings)
	{
		return peak(startSlots, route, patches, predictions, plantings, holdings, false);
	}

	public static int peak(int startSlots, Route route, List<Patch> patches,
		Function<Patch, PatchPrediction> predictions, Map<Patch, Crop> plantings, Holdings holdings,
		boolean skipPickFruit)
	{
		final boolean herbSack = holdings.countAny(SupplyItems.HERB_SACKS) > 0;
		int occupied = startSlots;
		int peak = startSlots;
		for (Patch patch : inRouteOrder(route, patches))
		{
			final PatchPrediction live = predictions.apply(patch);
			peak = Math.max(peak, occupied + harvestTake(patch, live, herbSack, skipPickFruit));
			final Crop crop = plantings.get(patch);
			if (crop != null && !crop.isSeed() && plantsThisRun(live))
			{
				occupied--;
			}
		}
		return peak;
	}

	/** Slots the next harvest here will take. Cactus spines and potato cacti do not stack. */
	public static int harvestTake(Patch patch, PatchPrediction live, boolean herbSack)
	{
		return harvestTake(patch, live, herbSack, false);
	}

	public static int harvestTake(Patch patch, PatchPrediction live, boolean herbSack, boolean skipPickFruit)
	{
		if (!harvestsNow(patch, live))
		{
			return 0;
		}
		if (skipPickFruit && patch.getType().bearsFruit())
		{
			return 0;
		}
		final PatchType type = patch.getType();
		if (type == PatchType.SEAWEED)
		{
			return 1;
		}
		if (type == PatchType.HESPORI || type == PatchType.ANIMA || type == PatchType.BELLADONNA)
		{
			return 0;
		}
		if (type == PatchType.HERB)
		{
			return herbSack ? 0 : SupplyCalculator.HERBS_PER_PATCH;
		}
		if (type == PatchType.MUSHROOM)
		{
			if (live != null && live.getState() == PatchState.HARVESTABLE)
			{
				return Math.max(1, Math.min(MUSHROOMS_PER_PATCH, 6 - live.getStage()));
			}
			return MUSHROOMS_PER_PATCH;
		}
		if (type == PatchType.CACTUS)
		{
			if (live != null && live.getCrop() == Crop.POTATO_CACTUS && live.getState() == PatchState.HARVESTABLE)
			{
				return Math.max(1, live.getStage());
			}
			return CACTUS_PER_PATCH;
		}
		if (type == PatchType.CELASTRUS)
		{
			return live != null && live.getState() == PatchState.HARVESTABLE ? Math.max(1, live.getStage()) : CELASTRUS_BARK;
		}
		if (type.bearsFruit())
		{
			return live != null && live.getState() == PatchState.HARVESTABLE ? Math.max(1, live.getStage())
				: SupplyCalculator.FRUIT_PER_TREE;
		}
		if (!type.isHealthChecked())
		{
			return SupplyCalculator.HERBS_PER_PATCH;
		}
		return 0;
	}

	static boolean harvestsNow(Patch patch, PatchPrediction live)
	{
		final PatchState state = live != null ? live.getState() : PatchState.UNKNOWN;
		if (state == PatchState.HARVESTABLE || state == PatchState.CHECK_HEALTH || state == PatchState.UNKNOWN)
		{
			return patch.getType() != PatchType.HESPORI && patch.getType() != PatchType.ANIMA
				&& (state != PatchState.CHECK_HEALTH || patch.getType().needsHealthCheck()
					|| patch.getType().harvestsBeforeClear());
		}
		return false;
	}

	private static boolean plantsThisRun(PatchPrediction live)
	{
		final PatchState state = live != null ? live.getState() : PatchState.UNKNOWN;
		return state != PatchState.GROWING && state != PatchState.DISEASED;
	}

	static List<Patch> inRouteOrder(Route route, List<Patch> patches)
	{
		if (route == null || route.getStops().isEmpty())
		{
			return patches;
		}
		final List<Patch> ordered = new ArrayList<>();
		for (RouteStop stop : route.getStops())
		{
			final Location at = stop.getLocation();
			for (Patch patch : patches)
			{
				if (patch.getLocation() == at)
				{
					ordered.add(patch);
				}
			}
		}
		return ordered.isEmpty() ? patches : ordered;
	}
}
