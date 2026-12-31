package com.farmrunpathfinder.route;

import com.farmrunpathfinder.data.Location;
import com.farmrunpathfinder.data.travel.BankTeleport;
import com.farmrunpathfinder.data.travel.TravelTimes;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiFunction;
import java.util.function.Function;
import lombok.Value;

/**
 * Isolates Hespori from farm inventories. Farm stretches are packed with {@link BankPlanner} as farm-only
 * supplies, then banks sit immediately before and after the Hespori stop. Seaweed-first keeps the dive bank.
 * Pure: slot counts and bank ways are passed in, so this can be tested without a client.
 */
final class HesporiPacker
{
	@Value
	static class Packed
	{
		Route route;
		List<BankPlanner.Visit> visits;
	}

	private HesporiPacker()
	{
	}

	static int hesporiAt(Route route)
	{
		final List<RouteStop> stops = route.getStops();
		for (int i = 0; i < stops.size(); i++)
		{
			if (stops.get(i).getLocation() == Location.HESPORI)
			{
				return i;
			}
		}
		return -1;
	}

	/**
	 * @param farmSlots slots for farm stops in [from, to) of {@code route}, without Hespori combat kit
	 * @param diveFirst the first stop is the seaweed dive, already its own inventory
	 * @return the route with farm bank legs updated, and every bank visit including the Hespori isolation banks
	 */
	static Packed pack(Route route, BankPlanner.Slots farmSlots, int slotLimit, BankTeleport teleport,
		BiFunction<Location, Location, Double> chainSaving, Function<Location, RouteStop> fromAnywhere,
		BankPlanner.Guild guild, boolean diveFirst)
	{
		final int hespori = hesporiAt(route);
		final List<RouteStop> stops = new ArrayList<>(route.getStops());
		final List<BankPlanner.Visit> visits = new ArrayList<>();
		double travel = route.getTravelSeconds();
		if (hespori < 0 || stops.size() < 2)
		{
			return new Packed(route, visits);
		}

		int farmFrom = 0;
		if (diveFirst && stops.get(0).getLocation() == Location.FOSSIL_ISLAND_UNDERWATER)
		{
			visits.add(isolation(0, Location.FOSSIL_ISLAND_UNDERWATER, teleport));
			farmFrom = 1;
		}

		final Stretch before = packFarm(route, stops, travel, farmFrom, hespori, farmSlots, slotLimit, teleport,
			chainSaving, fromAnywhere, guild);
		stops.clear();
		stops.addAll(before.stops);
		travel = before.travel;
		visits.addAll(before.visits);
		if (hespori > 0 && !(diveFirst && hespori == 1))
		{
			visits.add(isolation(hespori - 1, stops.get(hespori - 1).getLocation(), teleport));
		}

		if (hespori < stops.size() - 1)
		{
			visits.add(isolation(hespori, Location.HESPORI, teleport));
			final Stretch after = packFarm(route, stops, travel, hespori + 1, stops.size(), farmSlots, slotLimit,
				teleport, chainSaving, fromAnywhere, guild);
			stops.clear();
			stops.addAll(after.stops);
			travel = after.travel;
			visits.addAll(after.visits);
		}

		return new Packed(new Route(stops, route.getMode(), travel, route.getPatchSeconds(), route.getStartsFrom()),
			visits);
	}

	private static final class Stretch
	{
		final List<RouteStop> stops;
		final double travel;
		final List<BankPlanner.Visit> visits;

		Stretch(List<RouteStop> stops, double travel, List<BankPlanner.Visit> visits)
		{
			this.stops = stops;
			this.travel = travel;
			this.visits = visits;
		}
	}

	private static Stretch packFarm(Route route, List<RouteStop> stops, double travel, int from, int to,
		BankPlanner.Slots farmSlots, int slotLimit, BankTeleport teleport,
		BiFunction<Location, Location, Double> chainSaving, Function<Location, RouteStop> fromAnywhere,
		BankPlanner.Guild guild)
	{
		if (to - from <= 0)
		{
			return new Stretch(new ArrayList<>(stops), travel, new ArrayList<>());
		}
		double stretchTravel = 0;
		final List<RouteStop> slice = new ArrayList<>();
		for (int i = from; i < to; i++)
		{
			slice.add(stops.get(i));
			stretchTravel += stops.get(i).getLegSeconds();
		}
		final Route stretch = new Route(slice, route.getMode(), stretchTravel, 0, route.getStartsFrom());
		final BankPlanner.Slots local = (a, b) -> farmSlots.of(from + a, from + b);
		final BankPlanner.Guild localGuild = guild == null ? null : offset(guild, from);
		BankPlanner.Result result = BankPlanner.place(stretch, local, slotLimit, teleport, chainSaving, fromAnywhere,
			localGuild);
		if (result == null && guild != null)
		{
			result = BankPlanner.place(stretch, local, slotLimit, teleport, chainSaving, fromAnywhere);
		}
		if (result == null)
		{
			return new Stretch(new ArrayList<>(stops), travel, new ArrayList<>());
		}
		final List<RouteStop> onward = new ArrayList<>(stops);
		final List<RouteStop> packed = result.getRoute().getStops();
		for (int i = 0; i < packed.size(); i++)
		{
			onward.set(from + i, packed.get(i));
		}
		final List<BankPlanner.Visit> visits = new ArrayList<>();
		for (BankPlanner.Visit visit : result.getVisits())
		{
			visits.add(new BankPlanner.Visit(visit.getAfterStop() + from, visit.getLocation(), visit.getTeleport(),
				visit.getSeconds(), visit.getTrip()));
		}
		return new Stretch(onward, travel - stretchTravel + result.getRoute().getTravelSeconds(), visits);
	}

	private static BankPlanner.Guild offset(BankPlanner.Guild guild, int from)
	{
		return new BankPlanner.Guild()
		{
			@Override
			public boolean needsVault(int a, int b)
			{
				return guild.needsVault(from + a, from + b);
			}

			@Override
			public RouteStop to(Location start)
			{
				return guild.to(start);
			}

			@Override
			public RouteStop from(Location to)
			{
				return guild.from(to);
			}
		};
	}

	private static BankPlanner.Visit isolation(int afterStop, Location location, BankTeleport teleport)
	{
		final BankTeleport used = TravelTimes.bankTiles(location) == null ? teleport : null;
		return new BankPlanner.Visit(afterStop, location, used, BankPlanner.BANK_SECONDS, null);
	}
}
