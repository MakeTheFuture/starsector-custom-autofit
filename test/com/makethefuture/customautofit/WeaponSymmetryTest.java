package com.makethefuture.customautofit;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.fs.starfarer.api.combat.DamageType;
import com.fs.starfarer.api.combat.WeaponAPI.WeaponType;

/**
 * Standalone tests for mirrored weapon symmetry placement and Smart Weapon Group autofire defaults.
 * Run: javac -cp "lib/*:compiled/main" ... WeaponSymmetryTest.java && java ... com.makethefuture.customautofit.WeaponSymmetryTest
 *
 * Slot coordinates come straight from the vanilla .ship files (locations = [forward x, lateral y], +y = port):
 *   eagle WS007 [119,26] / WS008 [119,-25] / WS013 [110,0]  (medium ballistic hardpoints)
 *   eagle WS005 [13,42] a60 / WS006 [13,-42] a-60 / WS009 [34,0] a0 (medium energy turrets)
 */
public class WeaponSymmetryTest {

    private static int passed = 0;
    private static int failed = 0;

    private static void check(String name, boolean ok, String detail) {
        if (ok) {
            passed++;
            System.out.println("  PASS " + name);
        } else {
            failed++;
            System.out.println("  FAIL " + name + "  -> " + detail);
        }
    }

    private static WeaponPlanner.SlotSpec slot(String id, WeaponPlanner.SlotSize size, WeaponPlanner.SlotRole role,
                                               boolean hardpoint, float angle, float x, float y, float arc, String type) {
        return new WeaponPlanner.SlotSpec(id, size, role, hardpoint, angle, null, x, y, arc, type);
    }

    private static WeaponPlanner.WeaponCandidate weapon(String id, String key, WeaponPlanner.SlotSize size,
                                                        float op, int qty, Set<String> compat) {
        return new WeaponPlanner.WeaponCandidate(key, id, size, WeaponPlanner.DamageCategory.KINETIC,
                false, false, false, false, false, 900f, 150f, 180f, 120f, 0.8f, op, 0f, false, false, qty, compat);
    }

    private static Set<String> set(String... ids) {
        return new HashSet<String>(Arrays.asList(ids));
    }

    private static List<WeaponPlanner.SlotSpec> eagleBallistic() {
        return Arrays.asList(
                slot("WS007", WeaponPlanner.SlotSize.MEDIUM, WeaponPlanner.SlotRole.PRIMARY, true, 0f, 119f, 26f, 5f, "BALLISTIC"),
                slot("WS008", WeaponPlanner.SlotSize.MEDIUM, WeaponPlanner.SlotRole.PRIMARY, true, 0f, 119f, -25f, 5f, "BALLISTIC"),
                slot("WS013", WeaponPlanner.SlotSize.MEDIUM, WeaponPlanner.SlotRole.PRIMARY, true, 0f, 110f, 0f, 5f, "BALLISTIC"));
    }

    private static List<WeaponPlanner.SlotSpec> eagleEnergy() {
        return Arrays.asList(
                slot("WS005", WeaponPlanner.SlotSize.MEDIUM, WeaponPlanner.SlotRole.PRIMARY, false, 60f, 13f, 42f, 170f, "ENERGY"),
                slot("WS006", WeaponPlanner.SlotSize.MEDIUM, WeaponPlanner.SlotRole.PRIMARY, false, -60f, 13f, -42f, 170f, "ENERGY"),
                slot("WS009", WeaponPlanner.SlotSize.MEDIUM, WeaponPlanner.SlotRole.PRIMARY, false, 0f, 34f, 0f, 210f, "ENERGY"));
    }

    private static Map<String, WeaponPlanner.WeaponCandidate> assign(Object... kv) {
        Map<String, WeaponPlanner.WeaponCandidate> m = new LinkedHashMap<String, WeaponPlanner.WeaponCandidate>();
        for (int i = 0; i < kv.length; i += 2) m.put((String) kv[i], (WeaponPlanner.WeaponCandidate) kv[i + 1]);
        return m;
    }

    private static String id(Map<String, WeaponPlanner.WeaponCandidate> m, String slot) {
        WeaponPlanner.WeaponCandidate c = m.get(slot);
        return c == null ? null : c.weaponId;
    }

    private static boolean sameMultiset(Map<String, WeaponPlanner.WeaponCandidate> a, Map<String, WeaponPlanner.WeaponCandidate> b) {
        List<String> x = new ArrayList<String>();
        List<String> y = new ArrayList<String>();
        for (WeaponPlanner.WeaponCandidate c : a.values()) x.add(c.candidateKey);
        for (WeaponPlanner.WeaponCandidate c : b.values()) y.add(c.candidateKey);
        Collections.sort(x);
        Collections.sort(y);
        return x.equals(y);
    }

    private static float totalOp(Map<String, WeaponPlanner.WeaponCandidate> a) {
        float t = 0;
        for (WeaponPlanner.WeaponCandidate c : a.values()) t += c.opCost;
        return t;
    }

    public static void main(String[] args) {
        testEagleBallistic();
        testEagleEnergy();
        testFourMirroredSlots();
        testAsymmetricAndRear();
        testLockedAndMissingGeometry();
        testIncompatibleSlotNotMoved();
        testMirrorDetection();
        testEndToEndPlanner();
        testSmartGroupAutofireDefaults();
        System.out.println();
        System.out.println("WeaponSymmetryTest: " + passed + " passed, " + failed + " failed");
        if (failed > 0) System.exit(1);
    }

    private static void testEagleBallistic() {
        System.out.println("-- Eagle 3 medium ballistic: 2x Heavy Mortar + 1x Heavy Autocannon --");
        Set<String> all = set("WS007", "WS008", "WS013");
        WeaponPlanner.WeaponCandidate m1 = weapon("heavymortar", "hm#0", WeaponPlanner.SlotSize.MEDIUM, 12f, 1, all);
        WeaponPlanner.WeaponCandidate m2 = weapon("heavymortar", "hm#1", WeaponPlanner.SlotSize.MEDIUM, 12f, 1, all);
        WeaponPlanner.WeaponCandidate ac = weapon("heavyac", "ac#0", WeaponPlanner.SlotSize.MEDIUM, 15f, 1, all);
        // the reported bug: mortar left, mortar center, autocannon right
        Map<String, WeaponPlanner.WeaponCandidate> in = assign("WS007", m1, "WS013", m2, "WS008", ac);
        Map<String, WeaponPlanner.WeaponCandidate> out = WeaponSymmetryPlanner.redistribute(eagleBallistic(), in, null);
        check("Autocannon on center", "heavyac".equals(id(out, "WS013")), String.valueOf(out.keySet()));
        check("Mortars on left and right", "heavymortar".equals(id(out, "WS007")) && "heavymortar".equals(id(out, "WS008")), out.toString());
        check("Same weapons / OP", sameMultiset(in, out) && totalOp(in) == totalOp(out), "changed");
        // already symmetric stays put
        Map<String, WeaponPlanner.WeaponCandidate> ok = assign("WS007", m1, "WS013", ac, "WS008", m2);
        Map<String, WeaponPlanner.WeaponCandidate> same = WeaponSymmetryPlanner.redistribute(eagleBallistic(), ok, null);
        check("Already symmetric layout unchanged", same.get("WS007") == m1 && same.get("WS013") == ac && same.get("WS008") == m2, same.toString());
        // two mortars only: pair on the sides, centerline empty
        Map<String, WeaponPlanner.WeaponCandidate> two = WeaponSymmetryPlanner.redistribute(eagleBallistic(), assign("WS013", m1, "WS008", m2), null);
        check("Pair without singleton goes left/right, center stays empty",
                two.get("WS007") != null && two.get("WS008") != null && two.get("WS013") == null, two.toString());
    }

    private static void testEagleEnergy() {
        System.out.println("-- Eagle 3 medium energy: 2x Phase Lance + 1x PD Laser --");
        Set<String> all = set("WS005", "WS006", "WS009");
        WeaponPlanner.WeaponCandidate l1 = weapon("phaselance", "pl#0", WeaponPlanner.SlotSize.MEDIUM, 14f, 1, all);
        WeaponPlanner.WeaponCandidate l2 = weapon("phaselance", "pl#1", WeaponPlanner.SlotSize.MEDIUM, 14f, 1, all);
        WeaponPlanner.WeaponCandidate pd = weapon("pdlaser", "pd#0", WeaponPlanner.SlotSize.MEDIUM, 6f, 1, all);
        Map<String, WeaponPlanner.WeaponCandidate> in = assign("WS009", l1, "WS005", l2, "WS006", pd);
        Map<String, WeaponPlanner.WeaponCandidate> out = WeaponSymmetryPlanner.redistribute(eagleEnergy(), in, null);
        check("PD Laser on center", "pdlaser".equals(id(out, "WS009")), out.toString());
        check("Phase Lances on left and right", "phaselance".equals(id(out, "WS005")) && "phaselance".equals(id(out, "WS006")), out.toString());
        check("Same weapons / OP", sameMultiset(in, out) && totalOp(in) == totalOp(out), "changed");
    }

    private static void testFourMirroredSlots() {
        System.out.println("-- 4 mirrored slots: 2x A + 2x B --");
        List<WeaponPlanner.SlotSpec> slots = Arrays.asList(
                slot("FL", WeaponPlanner.SlotSize.MEDIUM, WeaponPlanner.SlotRole.PRIMARY, false, 10f, 100f, 30f, 120f, "BALLISTIC"),
                slot("FR", WeaponPlanner.SlotSize.MEDIUM, WeaponPlanner.SlotRole.PRIMARY, false, -10f, 100f, -30f, 120f, "BALLISTIC"),
                slot("RL", WeaponPlanner.SlotSize.MEDIUM, WeaponPlanner.SlotRole.PRIMARY, false, 10f, 20f, 30f, 120f, "BALLISTIC"),
                slot("RR", WeaponPlanner.SlotSize.MEDIUM, WeaponPlanner.SlotRole.PRIMARY, false, -10f, 20f, -30f, 120f, "BALLISTIC"));
        Set<String> all = set("FL", "FR", "RL", "RR");
        WeaponPlanner.WeaponCandidate a1 = weapon("A", "a#0", WeaponPlanner.SlotSize.MEDIUM, 10f, 1, all);
        WeaponPlanner.WeaponCandidate a2 = weapon("A", "a#1", WeaponPlanner.SlotSize.MEDIUM, 10f, 1, all);
        WeaponPlanner.WeaponCandidate b1 = weapon("B", "b#0", WeaponPlanner.SlotSize.MEDIUM, 8f, 1, all);
        WeaponPlanner.WeaponCandidate b2 = weapon("B", "b#1", WeaponPlanner.SlotSize.MEDIUM, 8f, 1, all);
        // A,B across the front pair, A,B across the rear pair; planner order puts A first
        Map<String, WeaponPlanner.WeaponCandidate> in = assign("FL", a1, "RL", a2, "FR", b1, "RR", b2);
        Map<String, WeaponPlanner.WeaponCandidate> out = WeaponSymmetryPlanner.redistribute(slots, in, null);
        check("Front pair A/A", "A".equals(id(out, "FL")) && "A".equals(id(out, "FR")), out.toString());
        check("Rear pair B/B", "B".equals(id(out, "RL")) && "B".equals(id(out, "RR")), out.toString());
        check("Never A/B on a mirrored pair", id(out, "FL").equals(id(out, "FR")) && id(out, "RL").equals(id(out, "RR")), out.toString());
        check("Same weapons / OP", sameMultiset(in, out) && totalOp(in) == totalOp(out), "changed");
    }

    private static void testAsymmetricAndRear() {
        System.out.println("-- Asymmetric hulls and rear vs forward --");
        // Odyssey-style: single off-center slots with no mirror
        List<WeaponPlanner.SlotSpec> odyssey = Arrays.asList(
                slot("WS008", WeaponPlanner.SlotSize.SMALL, WeaponPlanner.SlotRole.PRIMARY, false, -60f, 160f, -15f, 170f, "ENERGY"),
                slot("WS009", WeaponPlanner.SlotSize.SMALL, WeaponPlanner.SlotRole.PRIMARY, false, -70f, 131f, -28f, 170f, "ENERGY"),
                slot("WS010", WeaponPlanner.SlotSize.SMALL, WeaponPlanner.SlotRole.PRIMARY, false, 90f, 110f, 51f, 210f, "ENERGY"));
        Set<String> all = set("WS008", "WS009", "WS010");
        WeaponPlanner.WeaponCandidate x = weapon("X", "x#0", WeaponPlanner.SlotSize.SMALL, 4f, 1, all);
        WeaponPlanner.WeaponCandidate y = weapon("Y", "y#0", WeaponPlanner.SlotSize.SMALL, 4f, 1, all);
        WeaponPlanner.WeaponCandidate x2 = weapon("X", "x#1", WeaponPlanner.SlotSize.SMALL, 4f, 1, all);
        Map<String, WeaponPlanner.WeaponCandidate> in = assign("WS008", x, "WS009", y, "WS010", x2);
        Map<String, WeaponPlanner.WeaponCandidate> out = WeaponSymmetryPlanner.redistribute(odyssey, in, null);
        check("No mirrors found -> layout unchanged, no crash",
                out.get("WS008") == x && out.get("WS009") == y && out.get("WS010") == x2, out.toString());

        // Rear PD turrets must not be swapped with a forward weapon of the same size/type
        List<WeaponPlanner.SlotSpec> mixed = Arrays.asList(
                slot("FWD_L", WeaponPlanner.SlotSize.SMALL, WeaponPlanner.SlotRole.PRIMARY, true, 0f, 80f, 20f, 5f, "BALLISTIC"),
                slot("FWD_R", WeaponPlanner.SlotSize.SMALL, WeaponPlanner.SlotRole.PRIMARY, true, 0f, 80f, -20f, 5f, "BALLISTIC"),
                slot("REAR_C", WeaponPlanner.SlotSize.SMALL, WeaponPlanner.SlotRole.POINT_DEFENSE, false, 180f, -50f, 0f, 270f, "BALLISTIC"));
        Set<String> all2 = set("FWD_L", "FWD_R", "REAR_C");
        WeaponPlanner.WeaponCandidate g1 = weapon("gun", "g#0", WeaponPlanner.SlotSize.SMALL, 5f, 1, all2);
        WeaponPlanner.WeaponCandidate g2 = weapon("gun", "g#1", WeaponPlanner.SlotSize.SMALL, 5f, 1, all2);
        WeaponPlanner.WeaponCandidate pd = weapon("vulcan", "v#0", WeaponPlanner.SlotSize.SMALL, 3f, 1, all2);
        Map<String, WeaponPlanner.WeaponCandidate> in2 = assign("FWD_L", g1, "FWD_R", g2, "REAR_C", pd);
        Map<String, WeaponPlanner.WeaponCandidate> out2 = WeaponSymmetryPlanner.redistribute(mixed, in2, null);
        check("Rear PD stays rear, forward guns stay forward",
                out2.get("REAR_C") == pd && out2.get("FWD_L") == g1 && out2.get("FWD_R") == g2, out2.toString());

        // Forward pair + a rear slot with the same type/size/role but rear facing: separate buckets
        List<WeaponPlanner.SlotSpec> rearSame = Arrays.asList(
                slot("F1", WeaponPlanner.SlotSize.SMALL, WeaponPlanner.SlotRole.PRIMARY, false, 20f, 80f, 20f, 120f, "ENERGY"),
                slot("F2", WeaponPlanner.SlotSize.SMALL, WeaponPlanner.SlotRole.PRIMARY, false, -20f, 80f, -20f, 120f, "ENERGY"),
                slot("R1", WeaponPlanner.SlotSize.SMALL, WeaponPlanner.SlotRole.PRIMARY, false, 180f, -60f, 0f, 120f, "ENERGY"));
        Set<String> all3 = set("F1", "F2", "R1");
        WeaponPlanner.WeaponCandidate e1 = weapon("E1", "e1", WeaponPlanner.SlotSize.SMALL, 4f, 1, all3);
        WeaponPlanner.WeaponCandidate e2 = weapon("E2", "e2", WeaponPlanner.SlotSize.SMALL, 4f, 1, all3);
        WeaponPlanner.WeaponCandidate e3 = weapon("E1", "e3", WeaponPlanner.SlotSize.SMALL, 4f, 1, all3);
        Map<String, WeaponPlanner.WeaponCandidate> out3 = WeaponSymmetryPlanner.redistribute(rearSame, assign("F1", e1, "F2", e2, "R1", e3), null);
        check("Rear-facing center slot is not used to balance the forward pair", out3.get("R1") == e3, out3.toString());
    }

    private static void testLockedAndMissingGeometry() {
        System.out.println("-- Built-in / locked / unknown-geometry slots never move --");
        Set<String> all = set("WS007", "WS008", "WS013");
        WeaponPlanner.WeaponCandidate m1 = weapon("heavymortar", "hm#0", WeaponPlanner.SlotSize.MEDIUM, 12f, 1, all);
        WeaponPlanner.WeaponCandidate m2 = weapon("heavymortar", "hm#1", WeaponPlanner.SlotSize.MEDIUM, 12f, 1, all);
        WeaponPlanner.WeaponCandidate ac = weapon("heavyac", "ac#0", WeaponPlanner.SlotSize.MEDIUM, 15f, 1, all);
        WeaponPlanner.WeaponCandidate builtIn = weapon("builtin_gun", "bi#0", WeaponPlanner.SlotSize.MEDIUM, 0f, 1, all);

        // Built-in / hidden slot ids are not in the slot spec list at all: their entries must survive untouched
        Map<String, WeaponPlanner.WeaponCandidate> in = assign("WS007", m1, "WS013", m2, "WS008", ac, "WS_BUILTIN", builtIn);
        Map<String, WeaponPlanner.WeaponCandidate> out = WeaponSymmetryPlanner.redistribute(eagleBallistic(), in, null);
        check("Slot outside the spec list keeps its weapon", out.get("WS_BUILTIN") == builtIn, out.toString());
        check("Mountable slots still symmetrized", "heavyac".equals(id(out, "WS013")), out.toString());

        // Explicitly locked slot (WS013 holds a kept weapon) must not be moved or used
        Map<String, WeaponPlanner.WeaponCandidate> lockedIn = assign("WS007", m1, "WS013", ac, "WS008", m2);
        Map<String, WeaponPlanner.WeaponCandidate> lockedOut =
                WeaponSymmetryPlanner.redistribute(eagleBallistic(), assign("WS007", m1, "WS013", m2, "WS008", ac), set("WS013"));
        check("Locked center slot untouched", lockedOut.get("WS013") == m2, lockedOut.toString());
        check("Locked layout == no change for remaining (single pair slot count)", lockedOut.size() == 3, lockedOut.toString());
        check("Already-symmetric with lock unchanged", WeaponSymmetryPlanner.redistribute(eagleBallistic(), lockedIn, set("WS013")).get("WS013") == ac, "moved");

        // Slots with no geometry (old constructor) are ignored
        List<WeaponPlanner.SlotSpec> noGeo = Arrays.asList(
                new WeaponPlanner.SlotSpec("WS007", WeaponPlanner.SlotSize.MEDIUM, WeaponPlanner.SlotRole.PRIMARY, true, 0f, null),
                new WeaponPlanner.SlotSpec("WS008", WeaponPlanner.SlotSize.MEDIUM, WeaponPlanner.SlotRole.PRIMARY, true, 0f, null),
                new WeaponPlanner.SlotSpec("WS013", WeaponPlanner.SlotSize.MEDIUM, WeaponPlanner.SlotRole.PRIMARY, true, 0f, null));
        Map<String, WeaponPlanner.WeaponCandidate> in2 = assign("WS007", m1, "WS013", m2, "WS008", ac);
        Map<String, WeaponPlanner.WeaponCandidate> out2 = WeaponSymmetryPlanner.redistribute(noGeo, in2, null);
        check("No geometry -> unchanged", out2.get("WS007") == m1 && out2.get("WS013") == m2 && out2.get("WS008") == ac, out2.toString());
    }

    private static void testIncompatibleSlotNotMoved() {
        System.out.println("-- Per-weapon slot compatibility is respected --");
        WeaponPlanner.WeaponCandidate m1 = weapon("heavymortar", "hm#0", WeaponPlanner.SlotSize.MEDIUM, 12f, 1, set("WS007", "WS013", "WS008"));
        WeaponPlanner.WeaponCandidate m2 = weapon("heavymortar", "hm#1", WeaponPlanner.SlotSize.MEDIUM, 12f, 1, set("WS007", "WS013", "WS008"));
        // this autocannon only fits WS008 (e.g. a slot-restricted weapon), so it cannot move to center
        WeaponPlanner.WeaponCandidate ac = weapon("heavyac", "ac#0", WeaponPlanner.SlotSize.MEDIUM, 15f, 1, set("WS008"));
        Map<String, WeaponPlanner.WeaponCandidate> in = assign("WS007", m1, "WS013", m2, "WS008", ac);
        Map<String, WeaponPlanner.WeaponCandidate> out = WeaponSymmetryPlanner.redistribute(eagleBallistic(), in, null);
        check("Incompatible move rejected, original kept", out.get("WS007") == m1 && out.get("WS013") == m2 && out.get("WS008") == ac, out.toString());
    }

    private static void testMirrorDetection() {
        System.out.println("-- Mirror detection (real hull coordinates) --");
        Map<String, String> eagle = WeaponSymmetryPlanner.mirrorPartners(eagleBallistic());
        check("Eagle WS007 <-> WS008 (y 26 / -25)", "WS008".equals(eagle.get("WS007")) && "WS007".equals(eagle.get("WS008")), eagle.toString());
        check("Eagle center WS013 has no mirror", !eagle.containsKey("WS013"), eagle.toString());
        Map<String, String> en = WeaponSymmetryPlanner.mirrorPartners(eagleEnergy());
        check("Eagle WS005 <-> WS006 (angles 60 / -60)", "WS006".equals(en.get("WS005")), en.toString());
        // Conquest-like: same position but different arc -> not mirrors
        List<WeaponPlanner.SlotSpec> arcDiff = Arrays.asList(
                slot("A", WeaponPlanner.SlotSize.SMALL, WeaponPlanner.SlotRole.PRIMARY, false, 30f, 100f, 40f, 150f, "ENERGY"),
                slot("B", WeaponPlanner.SlotSize.SMALL, WeaponPlanner.SlotRole.PRIMARY, false, -30f, 100f, -40f, 90f, "ENERGY"));
        check("Different arc -> not a mirrored pair", WeaponSymmetryPlanner.mirrorPartners(arcDiff).isEmpty(), "paired");
        List<WeaponPlanner.SlotSpec> angDiff = Arrays.asList(
                slot("A", WeaponPlanner.SlotSize.SMALL, WeaponPlanner.SlotRole.PRIMARY, false, 30f, 100f, 40f, 150f, "ENERGY"),
                slot("B", WeaponPlanner.SlotSize.SMALL, WeaponPlanner.SlotRole.PRIMARY, false, 30f, 100f, -40f, 150f, "ENERGY"));
        check("Same angle sign (not mirrored) -> not a pair", WeaponSymmetryPlanner.mirrorPartners(angDiff).isEmpty(), "paired");
        List<WeaponPlanner.SlotSpec> rear = Arrays.asList(
                slot("A", WeaponPlanner.SlotSize.SMALL, WeaponPlanner.SlotRole.PRIMARY, false, 155f, -62f, 30f, 190f, "ENERGY"),
                slot("B", WeaponPlanner.SlotSize.SMALL, WeaponPlanner.SlotRole.PRIMARY, false, 205f, -62f, -30f, 190f, "ENERGY"));
        check("Rear 155 / 205 (=-155) is a mirrored pair", WeaponSymmetryPlanner.mirrorPartners(rear).size() == 2, "unpaired");
        check("Centerline tolerance", WeaponSymmetryPlanner.isCenterline(slot("C", WeaponPlanner.SlotSize.SMALL, WeaponPlanner.SlotRole.PRIMARY, false, 0f, 1f, 2.4f, 10f, "ENERGY"))
                && !WeaponSymmetryPlanner.isCenterline(slot("C", WeaponPlanner.SlotSize.SMALL, WeaponPlanner.SlotRole.PRIMARY, false, 0f, 1f, 2.6f, 10f, "ENERGY")), "tol");
    }

    private static void testEndToEndPlanner() {
        System.out.println("-- WeaponPlanner.plan end to end (Eagle) --");
        WeaponPlanner planner = new WeaponPlanner();
        WeaponPlanner.ShipWeaponContext cruiser = new WeaponPlanner.ShipWeaponContext(
                HullmodPlanner.HullSizeCategory.CRUISER, 150, 120, 500f, 30, false, false, false, false);
        AutofitProfile profile = new AutofitProfile();
        profile.setPreset(FitPreset.BALANCED);

        Set<String> bal = set("WS007", "WS008", "WS013");
        List<WeaponPlanner.WeaponCandidate> inv = Arrays.asList(
                weapon("heavymortar", "hm", WeaponPlanner.SlotSize.MEDIUM, 12f, 2, bal),
                weapon("heavyac", "ac", WeaponPlanner.SlotSize.MEDIUM, 15f, 1, bal));
        WeaponPlanner.WeaponPlanResult res = planner.plan(cruiser, eagleBallistic(), inv, profile);
        check("All three ballistic slots filled", res.assignments.size() == 3, res.assignments.toString());
        check("Planner: autocannon center, mortars left/right",
                "heavyac".equals(id(res.assignments, "WS013"))
                        && "heavymortar".equals(id(res.assignments, "WS007")) && "heavymortar".equals(id(res.assignments, "WS008")),
                res.assignments.toString());
        check("Planner OP total unchanged by symmetry (12+12+15)", Math.abs(res.totalOPSpent - 39f) < 0.01f, "op=" + res.totalOPSpent);

        Set<String> en = set("WS005", "WS006", "WS009");
        List<WeaponPlanner.WeaponCandidate> inv2 = Arrays.asList(
                weapon("phaselance", "pl", WeaponPlanner.SlotSize.MEDIUM, 14f, 2, en),
                weapon("pdlaser", "pdl", WeaponPlanner.SlotSize.MEDIUM, 6f, 1, en));
        WeaponPlanner.WeaponPlanResult res2 = planner.plan(cruiser, eagleEnergy(), inv2, profile);
        check("Planner: PD laser center, phase lances left/right",
                res2.assignments.size() == 3 && "pdlaser".equals(id(res2.assignments, "WS009"))
                        && "phaselance".equals(id(res2.assignments, "WS005")) && "phaselance".equals(id(res2.assignments, "WS006")),
                res2.assignments.toString());
    }

    private static void testSmartGroupAutofireDefaults() {
        System.out.println("-- Smart Weapon Groups autofire defaults --");
        WeaponType BAL = WeaponType.BALLISTIC;
        List<WeaponGroupPlanner.WeaponSlotInfo> fitted = Arrays.asList(
                new WeaponGroupPlanner.WeaponSlotInfo("K1", BAL, DamageType.KINETIC, false, false, 10, "mark9", false),
                new WeaponGroupPlanner.WeaponSlotInfo("H1", WeaponType.ENERGY, DamageType.HIGH_EXPLOSIVE, false, false, 10, "pulselaser", false),
                new WeaponGroupPlanner.WeaponSlotInfo("M1", WeaponType.MISSILE, DamageType.HIGH_EXPLOSIVE, false, true, 12, "harpoon", false),
                new WeaponGroupPlanner.WeaponSlotInfo("M2", WeaponType.MISSILE, DamageType.HIGH_EXPLOSIVE, false, true, 12, "harpoon", false),
                new WeaponGroupPlanner.WeaponSlotInfo("P1", BAL, DamageType.KINETIC, true, false, 4, "vulcan", false));
        List<WeaponGroupPlanner.PlannedGroup> groups = WeaponGroupPlanner.plan(fitted);
        check("Four groups planned", groups.size() == 4, groups.toString());
        boolean nonMissileOn = true;
        boolean missileOff = true;
        int missileGroups = 0;
        for (WeaponGroupPlanner.PlannedGroup g : groups) {
            if (g.slotIds.contains("M1") || g.slotIds.contains("M2")) {
                missileGroups++;
                if (g.autofire) missileOff = false;
            } else if (!g.autofire) {
                nonMissileOn = false;
            }
        }
        check("All non-missile groups default to autofire=true", nonMissileOn, groups.toString());
        check("Missile group defaults to autofire=false", missileGroups == 1 && missileOff, groups.toString());
    }
}
