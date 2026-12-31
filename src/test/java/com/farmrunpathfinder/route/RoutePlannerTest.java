package com.farmrunpathfinder.route;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import com.farmrunpathfinder.access.AccessSnapshot;
import com.farmrunpathfinder.data.Location;
import com.farmrunpathfinder.data.MetaOrder;
import com.farmrunpathfinder.data.Patch;
import com.farmrunpathfinder.data.Unlock;
import com.farmrunpathfinder.data.poh.HousePortal;
import com.farmrunpathfinder.data.poh.JewelleryBoxTier;
import com.farmrunpathfinder.data.travel.FairyRingAccess;
import com.farmrunpathfinder.data.travel.TravelItem;
import com.farmrunpathfinder.data.travel.TravelMethod;
import com.farmrunpathfinder.data.travel.TravelTimes;
import com.farmrunpathfinder.run.RunTimings;
import com.farmrunpathfinder.settings.PohSetup;
import com.farmrunpathfinder.settings.RouteMode;
import com.farmrunpathfinder.settings.RunConfig;
import com.farmrunpathfinder.settings.TravelStyle;
import com.farmrunpathfinder.supply.Holdings;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.runelite.api.Quest;
import net.runelite.api.QuestState;
import net.runelite.api.Skill;
import net.runelite.api.gameval.ItemID;
import org.junit.Test;

public class RoutePlannerTest
{
	private static RoutePlanner.Leg leg(double seconds)
	{
		return new RoutePlanner.Leg(null, Departure.DIRECT, seconds, false, "");
	}

	/** Asymmetric costs where the cheap tour is 0 -> 2 -> 1 -> 3. */
	private static RoutePlanner.Leg[][] legs()
	{
		final double[][] c = {
			{0, 50, 1, 50},
			{50, 0, 50, 1},
			{50, 1, 0, 50},
			{1, 50, 50, 0},
		};
		final RoutePlanner.Leg[][] legs = new RoutePlanner.Leg[4][4];
		for (int i = 0; i < 4; i++)
		{
			for (int j = 0; j < 4; j++)
			{
				legs[i][j] = leg(c[i][j]);
			}
		}
		return legs;
	}

	private static RoutePlanner.Leg[] first(double... seconds)
	{
		return Arrays.stream(seconds).mapToObj(RoutePlannerTest::leg).toArray(RoutePlanner.Leg[]::new);
	}

	@Test
	public void exactOrderFindsTheCheapestTour()
	{
		final int[] order = RoutePlanner.exactOrder(first(1, 9, 9, 9), legs(), new double[4], -1);
		assertArrayEquals(new int[]{0, 2, 1, 3}, order);
	}

	@Test
	public void exactOrderRespectsTheStart()
	{
		final int[] order = RoutePlanner.exactOrder(first(1, 1, 1, 1), legs(), new double[4], 1);
		assertEquals(1, order[0]);
		assertArrayEquals(new int[]{1, 3, 0, 2}, order);
	}

	@Test
	public void nearestNeighbourMatchesExactOnASmallCase()
	{
		final int[] order = RoutePlanner.nearestNeighbourThenImprove(first(1, 9, 9, 9), legs(), new double[4], -1);
		assertArrayEquals(new int[]{0, 2, 1, 3}, order);
	}

	@Test
	public void endNearBankPullsTheBankLastWhenItCostsNothingElse()
	{
		final RoutePlanner.Leg[][] flat = new RoutePlanner.Leg[3][3];
		for (int i = 0; i < 3; i++)
		{
			for (int j = 0; j < 3; j++)
			{
				flat[i][j] = leg(5);
			}
		}
		final int[] order = RoutePlanner.exactOrder(first(5, 5, 5), flat, new double[]{30, 0, 30}, 0);
		assertEquals(1, order[2]);
	}

	@Test
	public void fixedOrderFollowsPreferenceThenAppendsTheRest()
	{
		final List<Location> stops = Arrays.asList(Location.CATHERBY, Location.WEISS, Location.LUMBRIDGE);
		final int[] order = RoutePlanner.fixedOrder(stops, Arrays.asList(Location.LUMBRIDGE, Location.CATHERBY), -1);
		assertArrayEquals(new int[]{2, 0, 1}, order);
	}

	@Test
	public void combinedMetaOrderHasEveryLocationOnce()
	{
		final List<Location> combined = MetaOrder.combined();
		final Set<Location> unique = EnumSet.noneOf(Location.class);
		unique.addAll(combined);
		assertEquals(combined.size(), unique.size());
		assertEquals(EnumSet.allOf(Location.class), unique);
		// Shared locations sit where they first appear: the Gnome Stronghold is in the tree order.
		assertTrue(combined.indexOf(Location.GNOME_STRONGHOLD) < combined.indexOf(Location.TREE_GNOME_VILLAGE));
		assertEquals(Location.FOSSIL_ISLAND_UNDERWATER, combined.get(combined.size() - 1));
	}

	@Test
	public void seaweedGoesLastOnAHerbRun()
	{
		final RunConfig config = new RunConfig().sanitise();
		final List<Patch> patches = Arrays.asList(Patch.CATHERBY_HERB, Patch.FOSSIL_ISLAND_SEAWEED_NORTH,
			Patch.FOSSIL_ISLAND_SEAWEED_SOUTH);
		final Route route = RoutePlanner.plan(patches, config, AccessSnapshot.UNKNOWN, Holdings.EMPTY, new PohSetup());
		assertEquals(Location.FOSSIL_ISLAND_UNDERWATER, route.getStops().get(route.getStops().size() - 1).getLocation());
	}

	@Test
	public void seaweedStaysFirstWhenAlreadyThere()
	{
		final RunConfig config = new RunConfig().sanitise();
		final List<Patch> patches = Arrays.asList(Patch.CATHERBY_HERB, Patch.FOSSIL_ISLAND_SEAWEED_NORTH);
		final Route route = RoutePlanner.plan(patches, config, AccessSnapshot.UNKNOWN, Holdings.EMPTY, new PohSetup(),
			LearnedTimes.NONE, Location.FOSSIL_ISLAND_UNDERWATER, null, 0);
		assertEquals(Location.FOSSIL_ISLAND_UNDERWATER, route.getStops().get(0).getLocation());
	}

	@Test
	public void walksWhenNothingFasterIsUsableAndTakesTheSpiritTreeOnToTreeGnomeVillage()
	{
		final RunConfig config = new RunConfig().sanitise();
		config.setStartLocation(Location.FALADOR_PARK);
		// No teleports owned and too low Magic to cast any: walking is the only way to the farm.
		final Map<Skill, Integer> levels = new EnumMap<>(Skill.class);
		levels.put(Skill.MAGIC, 1);
		levels.put(Skill.FARMING, 99);
		final AccessSnapshot noTeleports = new AccessSnapshot(true, Collections.emptyMap(), levels,
			Collections.emptySet(), Collections.emptySet(), null);
		final List<Patch> patches = Arrays.asList(Patch.FALADOR_TREE, Patch.FALADOR_HERB);
		final Route route = RoutePlanner.plan(patches, config, noTeleports, Holdings.EMPTY, new PohSetup());
		assertEquals(Location.FALADOR_PARK, route.getStops().get(0).getLocation());
		assertEquals(Departure.WALK, route.getStops().get(1).getDeparture());

		config.setStartLocation(Location.GNOME_STRONGHOLD);
		final Route gnomes = RoutePlanner.plan(
			Arrays.asList(Patch.GNOME_STRONGHOLD_FRUIT_TREE, Patch.TREE_GNOME_VILLAGE_FRUIT_TREE), config,
			AccessSnapshot.UNKNOWN, Holdings.EMPTY, new PohSetup());
		final RouteStop village = gnomes.getStops().get(1);
		assertEquals(Location.TREE_GNOME_VILLAGE, village.getLocation());
		assertEquals(TravelMethod.SPIRIT_TREE_TREE_GNOME_VILLAGE, village.getMethod());
	}

	@Test
	public void ringByAStopIsAsFarAsArrivingThereByRing()
	{
		// The walk from CIR as measured on Shortest Path's map, not the old 28-tile size (docs/REBUILD.md)
		assertEquals(Integer.valueOf(82), TravelTimes.fairyRingTiles(Location.FARMING_GUILD));
		assertEquals(null, TravelTimes.fairyRingTiles(Location.TAVERLEY));
	}

	@Test
	public void everyWayToAFairyRingHasADeparture()
	{
		for (FairyRingAccess way : FairyRingAccess.values())
		{
			assertEquals(way, Departure.of(way).getFairyRingAccess());
		}
		final RouteStop stop = new RouteStop(Location.FARMING_GUILD, TravelMethod.FAIRY_RING_CIR,
			Departure.FAIRY_RING_SLAYER_RING, 30, false);
		assertEquals("Fairy ring CIR (from AJR by slayer ring)", stop.describeTravel());
	}

	@Test
	public void preferWalkingPairsFaladorParkAndTaverley()
	{
		final RunConfig config = new RunConfig().sanitise();
		config.setStartLocation(Location.VARROCK);
		final List<Patch> patches = Arrays.asList(Patch.VARROCK_TREE, Patch.FALADOR_TREE, Patch.TAVERLEY_TREE);
		// 66 Agility: over the rocks north-west of Falador
		final AccessSnapshot agile = new AccessSnapshot(true, Collections.emptyMap(),
			Collections.singletonMap(Skill.AGILITY, 66), Collections.emptySet(), Collections.emptySet(), null);
		final Route walking = RoutePlanner.plan(patches, config, agile, Holdings.EMPTY, new PohSetup());
		// One teleport into the pair, then a walk between them
		assertEquals(Departure.WALK, walking.getStops().get(2).getDeparture());

		config.setPreferWalking(false);
		final Route fastest = RoutePlanner.plan(patches, config, AccessSnapshot.UNKNOWN, Holdings.EMPTY, new PohSetup());
		assertEquals(Departure.DIRECT, fastest.getStops().get(2).getDeparture());
	}

	@Test
	public void maxCapeTeleportsFaladorParkToTaverley()
	{
		final RunConfig config = new RunConfig().sanitise();
		final Map<Skill, Integer> levels = new EnumMap<>(Skill.class);
		for (Skill skill : AccessSnapshot.REAL_SKILLS)
		{
			levels.put(skill, 99);
		}
		final AccessSnapshot maxed = new AccessSnapshot(true, Collections.emptyMap(), levels, Collections.emptySet(),
			Collections.emptySet(), null);
		final LearnedTimes walked = RunTimings.learned(Arrays.asList(
			new RunTimings.Leg("TAVERLEY", null, "WALK", 21, 1, "FALADOR_PARK"),
			new RunTimings.Leg("TAVERLEY", null, "WALK", 22, 2, "FALADOR_PARK"),
			new RunTimings.Leg("TAVERLEY", null, "WALK", 23, 3, "FALADOR_PARK")));
		final RouteStop leg = RoutePlanner.between(Location.FALADOR_PARK, Location.TAVERLEY, config, maxed,
			bank(ItemID.SKILLCAPE_MAX, 1), new PohSetup(), walked);
		assertEquals(TravelMethod.CONSTRUCTION_CAPE_TAVERLEY, leg.getMethod());
		assertEquals(Departure.DIRECT, leg.getDeparture());
		assertFalse(RoutePlanner.between(Location.FALADOR_PARK, Location.TAVERLEY, config, maxed,
			bank(ItemID.SKILLCAPE_MAX_ARDY, 1), new PohSetup(), walked).getMethod()
			== TravelMethod.CONSTRUCTION_CAPE_TAVERLEY);
		assertFalse(RoutePlanner.plan(Collections.singletonList(Patch.FARMING_GUILD_HERB), config, maxed,
			bank(ItemID.SKILLCAPE_MAX_ARDY, 1), new PohSetup()).getStops().get(0).getMethod()
			== TravelMethod.MAX_CAPE_FARMING_GUILD);
	}

	@Test
	public void metaModeUsesTheWikiOrderAndStartsAtTheStart()
	{
		final RunConfig config = new RunConfig().sanitise();
		config.setRouteMode(RouteMode.META);
		config.setStartLocation(Location.FARMING_GUILD);
		final List<Patch> patches = Arrays.asList(Patch.TAVERLEY_TREE, Patch.LUMBRIDGE_TREE, Patch.FARMING_GUILD_TREE);
		final Route route = RoutePlanner.plan(patches, config, AccessSnapshot.UNKNOWN, Holdings.EMPTY, new PohSetup());
		assertEquals(Location.FARMING_GUILD, route.getStops().get(0).getLocation());
		assertEquals(Location.LUMBRIDGE, route.getStops().get(1).getLocation());
		assertEquals(Location.TAVERLEY, route.getStops().get(2).getLocation());
	}

	private static Route fromGuild(List<Patch> patches, RunConfig config)
	{
		return RoutePlanner.plan(patches, config, AccessSnapshot.UNKNOWN, Holdings.EMPTY, new PohSetup(),
			LearnedTimes.NONE, null, null, 0, Location.FARMING_GUILD);
	}

	@Test
	public void seedsInTheVaultStartTheRunAtTheGuild()
	{
		// Issue #8: the guild is a stop, so the run starts there, the usual way
		final RunConfig config = new RunConfig().sanitise();
		final List<Patch> withGuild = Arrays.asList(Patch.TAVERLEY_TREE, Patch.LUMBRIDGE_TREE, Patch.FARMING_GUILD_TREE);
		final Route there = fromGuild(withGuild, config);
		assertEquals(Location.FARMING_GUILD, there.getStops().get(0).getLocation());
		assertNull(there.getStartsFrom());
		assertTrue(there.setsOffFrom(Location.FARMING_GUILD));

		// A start picked in the Run options comes first
		config.setStartLocation(Location.TAVERLEY);
		assertEquals(Location.TAVERLEY, fromGuild(withGuild, config).getStops().get(0).getLocation());
		assertFalse(fromGuild(withGuild, config).setsOffFrom(Location.FARMING_GUILD));
	}

	@Test
	public void withoutAGuildStopTheFirstLegSetsOffFromTheGuild()
	{
		// From the guild, its spirit tree reaches the Stronghold; from anywhere there's no tree to start from
		final RunConfig config = new RunConfig().sanitise();
		final Route route = fromGuild(Collections.singletonList(Patch.GNOME_STRONGHOLD_FRUIT_TREE), config);
		assertEquals(Location.FARMING_GUILD, route.getStartsFrom());
		assertTrue(route.setsOffFrom(Location.FARMING_GUILD));
		assertEquals(TravelMethod.SPIRIT_TREE_GNOME_STRONGHOLD, route.getStops().get(0).getMethod());
		assertNull(RoutePlanner.plan(Collections.singletonList(Patch.GNOME_STRONGHOLD_FRUIT_TREE), config,
			AccessSnapshot.UNKNOWN, Holdings.EMPTY, new PohSetup()).getStartsFrom());
	}

	@Test
	public void ownOrderFollowsTheSavedOrder()
	{
		final RunConfig config = new RunConfig().sanitise();
		config.setRouteMode(RouteMode.OFF);
		config.setCustomOrder(Arrays.asList(Location.TAVERLEY, Location.LUMBRIDGE));
		final List<Patch> patches = Arrays.asList(Patch.TAVERLEY_TREE, Patch.LUMBRIDGE_TREE, Patch.FARMING_GUILD_TREE);
		final Route route = RoutePlanner.plan(patches, config, AccessSnapshot.UNKNOWN, Holdings.EMPTY, new PohSetup());
		assertEquals(Location.TAVERLEY, route.getStops().get(0).getLocation());
		assertEquals(Location.LUMBRIDGE, route.getStops().get(1).getLocation());
		assertEquals(Location.FARMING_GUILD, route.getStops().get(2).getLocation());
	}

	private static long stopsUsing(Holdings holdings, boolean keepLast)
	{
		final RunConfig config = new RunConfig().sanitise();
		config.setStartLocation(Location.LUMBRIDGE);
		config.setKeepLastCharge(keepLast);
		// No spells to cast, so the skills necklace is the way to the Farming Guild, Falador Park and Varrock
		final Map<Skill, Integer> levels = new EnumMap<>(Skill.class);
		levels.put(Skill.MAGIC, 1);
		levels.put(Skill.FARMING, 99);
		final AccessSnapshot access = new AccessSnapshot(true, Collections.emptyMap(), levels,
			Collections.emptySet(), Collections.emptySet(), null);
		final Route route = RoutePlanner.plan(Arrays.asList(Patch.FARMING_GUILD_TREE, Patch.FALADOR_TREE,
			Patch.VARROCK_TREE), config, access, holdings, new PohSetup());
		return route.getStops().stream()
			.filter(s -> s.getMethod() != null && s.getMethod().getItem() == TravelItem.SKILLS_NECKLACE
				&& s.getDeparture() == Departure.DIRECT && !s.isNeedsSupplies())
			.count();
	}

	private static Holdings bank(int itemId, int count)
	{
		final Map<Holdings.Source, Map<Integer, Integer>> items = new EnumMap<>(Holdings.Source.class);
		items.put(Holdings.Source.BANK, Collections.singletonMap(itemId, count));
		return new Holdings(items, Collections.emptyMap(), Collections.emptySet(), true, false);
	}

	@Test
	public void chargesArePooledAcrossTheRun()
	{
		// One charge covers one stop, not every stop the necklace could reach
		assertEquals(1, stopsUsing(bank(ItemID.JEWL_NECKLACE_OF_SKILLS_1, 1), false));
		// Two necklaces (1) give two charges
		assertTrue(stopsUsing(bank(ItemID.JEWL_NECKLACE_OF_SKILLS_1, 2), false) <= 2);
		// Keeping the last charge of rechargeable jewellery: a single (1) isn't used at all
		assertEquals(0, stopsUsing(bank(ItemID.JEWL_NECKLACE_OF_SKILLS_1, 1), true));
	}

	@Test
	public void chargesHeldAddUpAcrossPieces()
	{
		final Map<Holdings.Source, Map<Integer, Integer>> items = new EnumMap<>(Holdings.Source.class);
		final Map<Integer, Integer> bank = new java.util.HashMap<>();
		bank.put(ItemID.NECKLACE_OF_MINIGAMES_8, 1);
		bank.put(ItemID.NECKLACE_OF_MINIGAMES_3, 2);
		items.put(Holdings.Source.BANK, bank);
		final Holdings holdings = new Holdings(items, Collections.emptyMap(), Collections.emptySet(), true, false);
		assertEquals(Integer.valueOf(14), ChargeBudget.held(TravelItem.GAMES_NECKLACE, holdings));
		// An eternal version never runs out
		assertEquals(null, ChargeBudget.held(TravelItem.SLAYER_RING, bank(ItemID.SLAYER_RING_ETERNAL, 1)));
	}

	@Test
	public void dailyLimitsCountTodaysUses()
	{
		final Map<Holdings.Source, Map<Integer, Integer>> items = new EnumMap<>(Holdings.Source.class);
		items.put(Holdings.Source.WORN, Collections.singletonMap(ItemID.ARDY_CAPE_MEDIUM, 1));
		// Cloak 2: three a day, two used
		final Holdings twoUsed = new Holdings(items, Collections.emptyMap(), Collections.emptySet(), true, false, -1,
			null, Collections.singletonMap(TravelMethod.ARDOUGNE_CLOAK_FARM, 2));
		assertEquals(Integer.valueOf(1), ChargeBudget.leftToday(TravelMethod.ARDOUGNE_CLOAK_FARM, twoUsed));
		final Holdings allUsed = new Holdings(items, Collections.emptyMap(), Collections.emptySet(), true, false, -1,
			null, Collections.singletonMap(TravelMethod.ARDOUGNE_CLOAK_FARM, 3));
		assertEquals(Integer.valueOf(0), ChargeBudget.leftToday(TravelMethod.ARDOUGNE_CLOAK_FARM, allUsed));
		// Cloak 4 and the Ardougne max cape are unlimited
		assertEquals(null, ChargeBudget.leftToday(TravelMethod.ARDOUGNE_CLOAK_FARM,
			bank(ItemID.ARDY_CAPE_ELITE, 1)));
		assertEquals(null, ChargeBudget.leftToday(TravelMethod.ARDOUGNE_CLOAK_FARM,
			bank(ItemID.SKILLCAPE_MAX_ARDY, 1)));
		assertEquals(Integer.valueOf(3), ChargeBudget.leftToday(TravelMethod.ARDOUGNE_CLOAK_FARM,
			bank(ItemID.ARDY_CAPE_MEDIUM, 1)));
	}

	@Test
	public void stylesPenaliseWhatTheyAvoid()
	{
		assertEquals(0, RoutePlanner.stylePenalty(TravelStyle.FASTEST, RoutePlanner.Cost.CHARGES), 1e-9);
		assertEquals(0, RoutePlanner.stylePenalty(TravelStyle.PREFER_FREE, RoutePlanner.Cost.FREE), 1e-9);
		assertTrue(RoutePlanner.stylePenalty(TravelStyle.PREFER_FREE, RoutePlanner.Cost.TABLET) > 0);
		assertTrue(RoutePlanner.stylePenalty(TravelStyle.SAVE_CHARGES, RoutePlanner.Cost.CHARGES) > 0);
		assertEquals(0, RoutePlanner.stylePenalty(TravelStyle.SAVE_CHARGES, RoutePlanner.Cost.RUNES), 1e-9);
		// Fewest items: a tablet per stop costs more than shared runes or one house tablet
		assertTrue(RoutePlanner.stylePenalty(TravelStyle.FEWEST_ITEMS, RoutePlanner.Cost.TABLET)
			> RoutePlanner.stylePenalty(TravelStyle.FEWEST_ITEMS, RoutePlanner.Cost.HOUSE));
	}

	@Test
	public void saveChargesWalksOrCastsInsteadOfANecklace()
	{
		// Skills necklace (6) and 99 Magic on the standard book: Fastest may take the necklace to Falador Park;
		// Save charges should cast Falador Teleport instead when it's only a little slower
		final RunConfig config = new RunConfig().sanitise();
		config.setStartLocation(Location.LUMBRIDGE);
		config.setPreferWalking(false);
		final Map<Skill, Integer> levels = new EnumMap<>(Skill.class);
		levels.put(Skill.MAGIC, 99);
		levels.put(Skill.FARMING, 99);
		final AccessSnapshot access = new AccessSnapshot(true, Collections.emptyMap(), levels,
			Collections.emptySet(), Collections.emptySet(), null);
		final Holdings necklace = bank(ItemID.JEWL_NECKLACE_OF_SKILLS_6, 1);
		config.setTravelStyle(TravelStyle.SAVE_CHARGES);
		final RouteStop stop = RoutePlanner.plan(Collections.singletonList(Patch.FALADOR_TREE), config, access,
			necklace, new PohSetup()).getStops().get(0);
		assertTrue(stop.getMethod() + "", stop.getMethod() == null || stop.getMethod().getItem() != TravelItem.SKILLS_NECKLACE);
	}

	@Test
	public void taverleyUsesTheHousePortalWhenTheBalloonIsSlower()
	{
		final Map<Quest, QuestState> quests = new EnumMap<>(Quest.class);
		quests.put(Quest.ENLIGHTENED_JOURNEY, QuestState.FINISHED);
		final Map<Skill, Integer> levels = new EnumMap<>(Skill.class);
		for (Skill skill : AccessSnapshot.REAL_SKILLS)
		{
			levels.put(skill, 99);
		}
		final Holdings maxCape = bank(ItemID.SKILLCAPE_MAX, 1);
		final RunConfig config = new RunConfig().sanitise();
		final Set<Unlock> balloon = EnumSet.of(Unlock.BALLOON_GRAND_TREE);

		final AccessSnapshot noPortal = new AccessSnapshot(true, quests, levels, Collections.emptySet(), balloon, null);
		assertEquals(TravelMethod.CONSTRUCTION_CAPE_TAVERLEY, RoutePlanner.between(Location.GNOME_STRONGHOLD,
			Location.TAVERLEY, config, noPortal, maxCape, new PohSetup(), LearnedTimes.NONE).getMethod());

		final AccessSnapshot taverleyPortal = new AccessSnapshot(true, quests, levels, Collections.emptySet(), balloon,
			HousePortal.TAVERLEY);
		assertEquals(TravelMethod.CONSTRUCTION_CAPE_TAVERLEY, RoutePlanner.between(Location.GNOME_STRONGHOLD,
			Location.TAVERLEY, config, taverleyPortal, maxCape, new PohSetup(), LearnedTimes.NONE).getMethod());
		assertEquals(TravelMethod.HOUSE_PORTAL_TAVERLEY, RoutePlanner.between(Location.GNOME_STRONGHOLD,
			Location.TAVERLEY, config, taverleyPortal, Holdings.EMPTY, new PohSetup(), LearnedTimes.NONE).getMethod());
	}

	@Test
	public void hosidiusUsesMaxCapePortalOverBookOfTheDead()
	{
		final Map<Quest, QuestState> quests = new EnumMap<>(Quest.class);
		quests.put(Quest.CLIENT_OF_KOUREND, QuestState.FINISHED);
		quests.put(Quest.THE_DEPTHS_OF_DESPAIR, QuestState.FINISHED);
		final Map<Skill, Integer> levels = new EnumMap<>(Skill.class);
		for (Skill skill : AccessSnapshot.REAL_SKILLS)
		{
			levels.put(skill, 99);
		}
		final AccessSnapshot access = new AccessSnapshot(true, quests, levels, Collections.emptySet(),
			Collections.emptySet(), HousePortal.BRIMHAVEN);
		final Map<Integer, Integer> bankItems = new HashMap<>();
		bankItems.put(ItemID.SKILLCAPE_MAX, 1);
		bankItems.put(ItemID.BOOK_OF_THE_DEAD, 1);
		bankItems.put(ItemID.SKILLCAPE_MAX_ARDY, 1);
		bankItems.put(ItemID.SKILLCAPE_QP, 1);
		bankItems.put(ItemID.SLAYER_RING_ETERNAL, 1);
		bankItems.put(ItemID.PENDANT_OF_ATES, 1);
		final Map<Holdings.Source, Map<Integer, Integer>> items = new EnumMap<>(Holdings.Source.class);
		items.put(Holdings.Source.BANK, bankItems);
		final Holdings holdings = new Holdings(items, Collections.emptyMap(), Collections.emptySet(), true, false);
		final RunConfig config = new RunConfig().sanitise();
		final PohSetup poh = new PohSetup();
		poh.setPortal(HousePortal.BRIMHAVEN);
		poh.setJewelleryBox(JewelleryBoxTier.ORNATE);
		poh.setFairyRing(true);
		poh.setSpiritTree(true);
		assertEquals(TravelMethod.CONSTRUCTION_CAPE_HOSIDIUS, RoutePlanner.between(null, Location.HOSIDIUS, config,
			access, holdings, poh, LearnedTimes.NONE).getMethod());
		assertEquals(TravelMethod.CONSTRUCTION_CAPE_HOSIDIUS, RoutePlanner.autoPick(Location.HOSIDIUS, config, access,
			holdings, poh, LearnedTimes.NONE).getMethod());
		assertEquals(TravelMethod.KHAREDSTS_MEMOIRS_LANCALLIUMS, RoutePlanner.autoPick(Location.HOSIDIUS, config, access,
			bank(ItemID.BOOK_OF_THE_DEAD, 1), poh, LearnedTimes.NONE).getMethod());

		final Map<Holdings.Source, Map<Integer, Integer>> worn = new EnumMap<>(Holdings.Source.class);
		worn.put(Holdings.Source.WORN, Collections.singletonMap(ItemID.SKILLCAPE_MAX_WORN, 1));
		worn.put(Holdings.Source.INVENTORY, Collections.singletonMap(ItemID.BOOK_OF_THE_DEAD, 1));
		assertEquals(TravelMethod.CONSTRUCTION_CAPE_HOSIDIUS, RoutePlanner.autoPick(Location.HOSIDIUS, config, access,
			new Holdings(worn, Collections.emptyMap(), Collections.emptySet(), false, false), poh,
			LearnedTimes.NONE).getMethod());
	}

	@Test
	public void greatConchUsesHouseFairyRingWithMaxCape()
	{
		final Map<Quest, QuestState> quests = new EnumMap<>(Quest.class);
		quests.put(Quest.TROUBLED_TORTUGANS, QuestState.IN_PROGRESS);
		final Map<Skill, Integer> levels = new EnumMap<>(Skill.class);
		for (Skill skill : AccessSnapshot.REAL_SKILLS)
		{
			levels.put(skill, 99);
		}
		final AccessSnapshot access = new AccessSnapshot(true, quests, levels, Collections.emptySet(),
			EnumSet.of(Unlock.FAIRY_RINGS), HousePortal.BRIMHAVEN);
		final Map<Integer, Integer> bankItems = new HashMap<>();
		bankItems.put(ItemID.SKILLCAPE_MAX, 1);
		bankItems.put(ItemID.LUNAR_MOONCLAN_LIMINAL_STAFF, 1);
		final Map<Holdings.Source, Map<Integer, Integer>> items = new EnumMap<>(Holdings.Source.class);
		items.put(Holdings.Source.BANK, bankItems);
		final Holdings holdings = new Holdings(items, Collections.emptyMap(), Collections.emptySet(), true, false);
		final RunConfig config = new RunConfig().sanitise();
		final PohSetup poh = new PohSetup();
		poh.setPortal(HousePortal.BRIMHAVEN);
		poh.setFairyRing(true);
		assertEquals(TravelMethod.FAIRY_RING_CJQ, RoutePlanner.between(null, Location.GREAT_CONCH, config, access,
			holdings, poh, LearnedTimes.NONE).getMethod());
		assertEquals(Departure.POH_FAIRY_RING, RoutePlanner.between(null, Location.GREAT_CONCH, config, access,
			holdings, poh, LearnedTimes.NONE).getDeparture());
	}

	@Test
	public void taiBwoUsesBrimhavenHouseOverFairyRing()
	{
		final Map<Quest, QuestState> quests = new EnumMap<>(Quest.class);
		quests.put(Quest.FAIRYTALE_II__CURE_A_QUEEN, QuestState.IN_PROGRESS);
		final Map<Skill, Integer> levels = new EnumMap<>(Skill.class);
		for (Skill skill : AccessSnapshot.REAL_SKILLS)
		{
			levels.put(skill, 99);
		}
		final Set<Unlock> rings = EnumSet.of(Unlock.FAIRY_RINGS);
		final Map<Integer, Integer> bankItems = new HashMap<>();
		bankItems.put(ItemID.SKILLCAPE_MAX, 1);
		bankItems.put(ItemID.LUNAR_MOONCLAN_LIMINAL_STAFF, 1);
		final Map<Holdings.Source, Map<Integer, Integer>> items = new EnumMap<>(Holdings.Source.class);
		items.put(Holdings.Source.BANK, bankItems);
		final Holdings maxCape = new Holdings(items, Collections.emptyMap(), Collections.emptySet(), true, false);
		final Holdings staff = bank(ItemID.LUNAR_MOONCLAN_LIMINAL_STAFF, 1);
		final RunConfig config = new RunConfig().sanitise();
		final PohSetup poh = new PohSetup();
		poh.setFairyRing(true);

		final AccessSnapshot rimmington = new AccessSnapshot(true, quests, levels, Collections.emptySet(), rings,
			HousePortal.RIMMINGTON);
		assertEquals(TravelMethod.CONSTRUCTION_CAPE_TAI_BWO, RoutePlanner.between(null, Location.TAI_BWO_WANNAI,
			config, rimmington, maxCape, poh, LearnedTimes.NONE).getMethod());

		final AccessSnapshot brimhaven = new AccessSnapshot(true, quests, levels, Collections.emptySet(), rings,
			HousePortal.BRIMHAVEN);
		poh.setPortal(HousePortal.BRIMHAVEN);
		assertEquals(TravelMethod.CONSTRUCTION_CAPE_TAI_BWO, RoutePlanner.between(null, Location.TAI_BWO_WANNAI,
			config, brimhaven, maxCape, poh, LearnedTimes.NONE).getMethod());
		assertEquals(TravelMethod.HOUSE_PORTAL_TAI_BWO, RoutePlanner.between(null, Location.TAI_BWO_WANNAI, config,
			brimhaven, Holdings.EMPTY, poh, LearnedTimes.NONE).getMethod());
		assertEquals(TravelMethod.FAIRY_RING_CKR, RoutePlanner.between(null, Location.TAI_BWO_WANNAI, config,
			rimmington, staff, poh, LearnedTimes.NONE).getMethod());
	}

	@Test
	public void mountedDigsitePendantReachesFossilIslandWithoutCarryingOne()
	{
		final RunConfig config = new RunConfig().sanitise();
		final PohSetup mounted = new PohSetup();
		mounted.setMountedDigsitePendant(true);
		final RouteStop island = RoutePlanner.between(null, Location.FOSSIL_ISLAND, config, AccessSnapshot.UNKNOWN,
			Holdings.EMPTY, mounted, LearnedTimes.NONE);
		assertEquals(TravelMethod.DIGSITE_PENDANT_FOSSIL_ISLAND, island.getMethod());
		assertEquals(Departure.POH_DIGSITE, island.getDeparture());
		assertFalse(island.isNeedsSupplies());

		final RouteStop seaweed = RoutePlanner.between(null, Location.FOSSIL_ISLAND_UNDERWATER, config,
			AccessSnapshot.UNKNOWN, Holdings.EMPTY, mounted, LearnedTimes.NONE);
		assertEquals(TravelMethod.DIGSITE_PENDANT_UNDERWATER, seaweed.getMethod());
		assertEquals(Departure.POH_DIGSITE, seaweed.getDeparture());
		assertFalse(seaweed.isNeedsSupplies());

		final RouteStop withoutMount = RoutePlanner.between(null, Location.FOSSIL_ISLAND, config,
			AccessSnapshot.UNKNOWN, Holdings.EMPTY, new PohSetup(), LearnedTimes.NONE);
		assertTrue(withoutMount.isNeedsSupplies());
	}
}
