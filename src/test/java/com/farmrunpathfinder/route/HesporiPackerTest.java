package com.farmrunpathfinder.route;

import com.farmrunpathfinder.data.Location;
import com.farmrunpathfinder.data.travel.BankTeleport;
import com.farmrunpathfinder.data.travel.TravelMethod;
import com.farmrunpathfinder.settings.RouteMode;
import com.farmrunpathfinder.supply.SupplyCalculator;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import org.junit.Test;

public class HesporiPackerTest
{
	private static RouteStop stop(Location location)
	{
		return new RouteStop(location, TravelMethod.LUMBRIDGE_TELEPORT, Departure.DIRECT, 20, false);
	}

	/**
	 * Farm stops, Hespori, then more farm stops. Gnome Stronghold is a cheap bank right after Hespori, so packing
	 * Hespori with farm stops cuts after that one stop even though four farm stops fit without the combat kit.
	 */
	private static final Route ROUTE = new Route(Arrays.asList(stop(Location.TAVERLEY), stop(Location.CATHERBY),
		stop(Location.HESPORI), stop(Location.GNOME_STRONGHOLD), stop(Location.LUMBRIDGE), stop(Location.AL_KHARID),
		stop(Location.VARROCK)), RouteMode.AUTOPILOT, 140, 0);

	private static final int FARM_SLOTS = 6;
	private static final int HESPORI_KIT = 16;

	private static BankPlanner.Slots farmOnly()
	{
		return (a, b) -> {
			int slots = 0;
			for (int i = a; i < b; i++)
			{
				if (ROUTE.getStops().get(i).getLocation() == Location.HESPORI)
				{
					throw new AssertionError("farm slots asked for a stretch that includes Hespori");
				}
				slots += FARM_SLOTS;
			}
			return slots;
		};
	}

	private static BankPlanner.Slots withKit(Route route)
	{
		return (a, b) -> {
			int slots = 0;
			for (int i = a; i < b; i++)
			{
				slots += route.getStops().get(i).getLocation() == Location.HESPORI ? FARM_SLOTS + HESPORI_KIT
					: FARM_SLOTS;
			}
			return slots;
		};
	}

	private static HesporiPacker.Packed pack(Route route, BankPlanner.Slots farmSlots, boolean diveFirst)
	{
		return HesporiPacker.pack(route, farmSlots, SupplyCalculator.INVENTORY_SLOTS, BankTeleport.RING_OF_DUELING,
			(from, to) -> 0.0, to -> new RouteStop(to, TravelMethod.LUMBRIDGE_TELEPORT, Departure.DIRECT, 25, false),
			null, diveFirst);
	}

	private static BankPlanner.Result mixedPlan(Route route)
	{
		return BankPlanner.place(route, withKit(route), SupplyCalculator.INVENTORY_SLOTS, BankTeleport.RING_OF_DUELING,
			(from, to) -> 0.0, to -> new RouteStop(to, TravelMethod.LUMBRIDGE_TELEPORT, Departure.DIRECT, 25, false));
	}

	/** Cuts the old split kept: BankPlanner visits from packing Hespori with farm stops, plus isolation banks. */
	private static List<Integer> leftoverCuts(Route route, BankPlanner.Result mixed)
	{
		final List<Integer> cuts = new ArrayList<>();
		for (BankPlanner.Visit visit : mixed.getVisits())
		{
			cuts.add(visit.getAfterStop());
		}
		final int hespori = HesporiPacker.hesporiAt(route);
		if (hespori > 0 && !cuts.contains(hespori - 1))
		{
			cuts.add(hespori - 1);
		}
		if (hespori < route.getStops().size() - 1 && !cuts.contains(hespori))
		{
			cuts.add(hespori);
		}
		cuts.sort(Integer::compareTo);
		return cuts;
	}

	private static int farmStopsAfterHespori(Route route, List<Integer> cuts)
	{
		final int hespori = HesporiPacker.hesporiAt(route);
		int end = route.getStops().size();
		for (int cut : cuts)
		{
			if (cut > hespori)
			{
				end = cut + 1;
				break;
			}
		}
		return end - (hespori + 1);
	}

	private static List<Integer> afterStops(List<BankPlanner.Visit> visits)
	{
		final List<Integer> cuts = new ArrayList<>();
		for (BankPlanner.Visit visit : visits)
		{
			cuts.add(visit.getAfterStop());
		}
		return cuts;
	}

	@Test
	public void farmInventoryAfterHesporiIsNotTheLeftoverFragment()
	{
		final BankPlanner.Result mixed = mixedPlan(ROUTE);
		final int leftover = farmStopsAfterHespori(ROUTE, leftoverCuts(ROUTE, mixed));
		final HesporiPacker.Packed packed = pack(ROUTE, farmOnly(), false);
		final int farmAfter = farmStopsAfterHespori(ROUTE, afterStops(packed.getVisits()));
		assertTrue("leftover fragment should be shorter than a farm-only inventory", leftover < farmAfter);
		assertTrue("more farm stops fit after Hespori than the leftover fragment", farmAfter > leftover);
		assertEquals(4, farmAfter);
	}

	@Test
	public void hesporiIsItsOwnInventoryWithBanksAroundIt()
	{
		final List<Integer> cuts = afterStops(pack(ROUTE, farmOnly(), false).getVisits());
		assertTrue(cuts.contains(1));
		assertTrue(cuts.contains(2));
		assertEquals(Location.CATHERBY, pack(ROUTE, farmOnly(), false).getVisits().get(indexOf(cuts, 1)).getLocation());
		assertEquals(Location.HESPORI, pack(ROUTE, farmOnly(), false).getVisits().get(indexOf(cuts, 2)).getLocation());
	}

	@Test
	public void leftoverMixedCutsDoNotRemain()
	{
		final List<Integer> leftover = leftoverCuts(ROUTE, mixedPlan(ROUTE));
		final List<Integer> packed = afterStops(pack(ROUTE, farmOnly(), false).getVisits());
		for (int cut : leftover)
		{
			if (cut != 1 && cut != 2)
			{
				assertTrue("leftover cut after stop " + cut + " should not remain", !packed.contains(cut)
					|| farmOnly().of(3, cut + 1) > SupplyCalculator.INVENTORY_SLOTS);
			}
		}
		assertEquals(Arrays.asList(1, 2), packed);
	}

	@Test
	public void farmStopsBeforeHesporiArePackedWithoutTheKit()
	{
		final Route before = new Route(Arrays.asList(stop(Location.TAVERLEY), stop(Location.CATHERBY),
			stop(Location.FALADOR_PARK), stop(Location.VARROCK), stop(Location.AL_KHARID), stop(Location.HESPORI),
			stop(Location.LUMBRIDGE)), RouteMode.AUTOPILOT, 140, 0);
		final BankPlanner.Slots farm = (a, b) -> {
			int slots = 0;
			for (int i = a; i < b; i++)
			{
				if (before.getStops().get(i).getLocation() == Location.HESPORI)
				{
					throw new AssertionError("farm slots asked for a stretch that includes Hespori");
				}
				slots += FARM_SLOTS;
			}
			return slots;
		};
		final List<Integer> cuts = afterStops(pack(before, farm, false).getVisits());
		assertTrue(cuts.contains(4));
		assertTrue(cuts.contains(5));
		// 5 farm stops * 6 = 30, so one farm bank before the isolation bank
		assertTrue(cuts.get(0) < 4);
		assertEquals(Integer.valueOf(4), cuts.get(cuts.size() - 2));
	}

	@Test
	public void hesporiFirstKeepsEveryStopAndTheBankAfterIt()
	{
		final Route first = new Route(Arrays.asList(stop(Location.HESPORI), stop(Location.CATHERBY),
			stop(Location.LUMBRIDGE), stop(Location.VARROCK)), RouteMode.AUTOPILOT, 80, 0);
		final BankPlanner.Slots farm = (a, b) -> {
			int slots = 0;
			for (int i = a; i < b; i++)
			{
				if (first.getStops().get(i).getLocation() == Location.HESPORI)
				{
					throw new AssertionError("farm slots asked for a stretch that includes Hespori");
				}
				slots += FARM_SLOTS;
			}
			return slots;
		};
		final HesporiPacker.Packed packed = pack(first, farm, false);
		assertEquals(4, packed.getRoute().getStops().size());
		assertEquals(Location.HESPORI, packed.getRoute().getStops().get(0).getLocation());
		assertEquals(Location.VARROCK, packed.getRoute().getStops().get(3).getLocation());
		assertEquals(Arrays.asList(0), afterStops(packed.getVisits()));
		assertEquals(Location.HESPORI, packed.getVisits().get(0).getLocation());
	}

	@Test
	public void diveThenHesporiKeepsEveryStopAndTheDiveBank()
	{
		final Route dive = new Route(Arrays.asList(stop(Location.FOSSIL_ISLAND_UNDERWATER), stop(Location.HESPORI),
			stop(Location.VARROCK), stop(Location.LUMBRIDGE)), RouteMode.AUTOPILOT, 80, 0);
		final BankPlanner.Slots farm = (a, b) -> {
			if (a < 2)
			{
				throw new AssertionError("dive and Hespori are not packed as a farm stretch");
			}
			return (b - a) * FARM_SLOTS;
		};
		final HesporiPacker.Packed packed = pack(dive, farm, true);
		assertEquals(4, packed.getRoute().getStops().size());
		assertEquals(Location.FOSSIL_ISLAND_UNDERWATER, packed.getRoute().getStops().get(0).getLocation());
		assertEquals(Location.HESPORI, packed.getRoute().getStops().get(1).getLocation());
		assertEquals(Arrays.asList(0, 1), afterStops(packed.getVisits()));
		assertEquals(Location.FOSSIL_ISLAND_UNDERWATER, packed.getVisits().get(0).getLocation());
		assertEquals(Location.HESPORI, packed.getVisits().get(1).getLocation());
	}

	@Test
	public void packingAfterMixedBankLegRewritesKeepsThePlannedFarmLegs()
	{
		final BankPlanner.Result mixed = mixedPlan(ROUTE);
		int rewritten = -1;
		for (int i = 0; i < ROUTE.getStops().size(); i++)
		{
			if (ROUTE.getStops().get(i).getLocation() != Location.HESPORI
				&& mixed.getRoute().getStops().get(i).getLegSeconds() != ROUTE.getStops().get(i).getLegSeconds())
			{
				rewritten = i;
			}
		}
		assertTrue("mixed packing should rewrite a farm leg after a bank", rewritten >= 0);
		final HesporiPacker.Packed packed = pack(ROUTE, farmOnly(), false);
		assertEquals(ROUTE.getStops().size(), packed.getRoute().getStops().size());
		for (int i = 0; i < ROUTE.getStops().size(); i++)
		{
			assertEquals(ROUTE.getStops().get(i).getLocation(), packed.getRoute().getStops().get(i).getLocation());
			assertEquals(ROUTE.getStops().get(i).getLegSeconds(), packed.getRoute().getStops().get(i).getLegSeconds(),
				1e-9);
		}
		assertEquals(ROUTE.getStops().get(rewritten).getLegSeconds(),
			packed.getRoute().getStops().get(rewritten).getLegSeconds(), 1e-9);
		assertTrue(mixed.getRoute().getStops().get(rewritten).getLegSeconds()
			!= packed.getRoute().getStops().get(rewritten).getLegSeconds());
		assertEquals(ROUTE.getTravelSeconds(), packed.getRoute().getTravelSeconds(), 1e-9);
	}

	@Test
	public void seaweedFirstKeepsTheDiveBankThenIsolatesHespori()
	{
		final Route dive = new Route(Arrays.asList(stop(Location.FOSSIL_ISLAND_UNDERWATER), stop(Location.CATHERBY),
			stop(Location.HESPORI), stop(Location.VARROCK), stop(Location.LUMBRIDGE)), RouteMode.AUTOPILOT, 100, 0);
		final BankPlanner.Slots farm = (a, b) -> {
			if (a == 0)
			{
				throw new AssertionError("dive supplies are not packed with the farm stretch");
			}
			int slots = 0;
			for (int i = a; i < b; i++)
			{
				if (dive.getStops().get(i).getLocation() == Location.HESPORI)
				{
					throw new AssertionError("farm slots asked for a stretch that includes Hespori");
				}
				slots += FARM_SLOTS;
			}
			return slots;
		};
		final List<Integer> cuts = afterStops(pack(dive, farm, true).getVisits());
		assertEquals(Arrays.asList(0, 1, 2), cuts);
		assertEquals(Location.FOSSIL_ISLAND_UNDERWATER, pack(dive, farm, true).getVisits().get(0).getLocation());
	}

	private static int indexOf(List<Integer> cuts, int after)
	{
		return cuts.indexOf(after);
	}
}
