package com.mcq_tracker.domain

/**
 * Port of the bundled reference catalog (`src/reference-data.js`,
 * `src/reference-elements.js` and `src/reference-sheets.js`). Everything is
 * local, written for the plugin and works offline.
 */
object ReferenceCatalog {
    data class Subject(val id: String, val label: String)
    data class Formula(val id: String, val subject: String, val name: String, val formula: String, val note: String)
    data class Constant(val id: String, val symbol: String, val name: String, val value: String, val unit: String)
    data class Element(
        val z: Int,
        val symbol: String,
        val name: String,
        val mass: String,
        val category: String,
        val group: Int,
        val period: Int,
        val block: String
    )
    data class ElementCategory(val id: String, val label: String)
    data class UnitCircleRow(val degrees: Int, val radians: String, val sin: String, val cos: String, val tan: String)
    data class TrigIdentity(val name: String, val formula: String)
    data class TrigGroup(val group: String, val items: List<TrigIdentity>)
    data class Codon(val codon: String, val code: String, val aminoAcid: String, val stop: Boolean)

    data class Punnett(
        val parentA: String,
        val parentB: String,
        val cells: List<String>,
        val counts: Map<String, Int>,
        val total: Int,
        val ratio: String,
        val dominant: Int,
        val recessive: Int
    )

    val SUBJECTS: List<Subject> = listOf(
        Subject("all", "All"),
        Subject("math", "Math"),
        Subject("physics", "Physics"),
        Subject("chemistry", "Chemistry"),
        Subject("biology", "Biology"),
    )

    val FORMULAS: List<Formula> = listOf(
        Formula("quadratic", "math", "Quadratic formula", "x = (-b +/- sqrt(b^2 - 4ac)) / 2a", "For ax^2 + bx + c = 0, with a != 0."),
        Formula("slope", "math", "Slope", "m = (y2 - y1) / (x2 - x1)", "Rise over run for the line through two points."),
        Formula("distance", "math", "Distance between points", "d = sqrt((x2 - x1)^2 + (y2 - y1)^2)", "The length of the segment joining two points."),
        Formula("midpoint", "math", "Midpoint", "M = ((x1 + x2) / 2, (y1 + y2) / 2)", "The point halfway between two points."),
        Formula("circle-area", "math", "Area of a circle", "A = pi r^2", "r is the radius."),
        Formula("circle-circumference", "math", "Circumference of a circle", "C = 2 pi r", "r is the radius; C = pi d for diameter d."),
        Formula("pythagorean", "math", "Pythagorean theorem", "a^2 + b^2 = c^2", "For a right triangle, c is the hypotenuse."),
        Formula("arithmetic-sequence", "math", "Arithmetic sequence", "a_n = a_1 + (n - 1)d", "d is the common difference."),
        Formula("geometric-sequence", "math", "Geometric sequence", "a_n = a_1 r^(n - 1)", "r is the common ratio."),
        Formula("compound-interest", "math", "Compound interest", "A = P(1 + r/n)^(nt)", "P principal, r annual rate as a decimal, n compounds per year."),
        Formula("exponential-growth", "math", "Exponential growth or decay", "y = a(1 + r)^t", "r is the growth rate; use a negative r for decay."),
        Formula("log-product", "math", "Logarithm product rule", "log_b(xy) = log_b(x) + log_b(y)", "Also log_b(x/y) = log_b(x) - log_b(y)."),
        Formula("change-of-base", "math", "Change of base", "log_b(x) = ln(x) / ln(b)", "Useful when a calculator only has ln or log base 10."),
        Formula("probability-complement", "math", "Complement rule", "P(A') = 1 - P(A)", "The probability that A does not happen."),
        Formula("conditional-probability", "math", "Conditional probability", "P(A | B) = P(A and B) / P(B)", "Requires P(B) > 0."),
        Formula("binomial-probability", "math", "Binomial probability", "P(X = k) = C(n, k) p^k (1 - p)^(n - k)", "C(n, k) is the number of ways to choose k successes from n trials."),
        Formula("standard-deviation", "math", "Standard deviation of a sample", "s = sqrt(sum((x - mean)^2) / (n - 1))", "Use n in the denominator for a population standard deviation."),
        Formula("z-score", "math", "z-score", "z = (x - mean) / standard deviation", "How many standard deviations a value lies from the mean."),
        Formula("velocity-time", "physics", "Velocity with constant acceleration", "v = v0 + at", "v0 is the initial velocity."),
        Formula("displacement-time", "physics", "Displacement with constant acceleration", "dx = v0 t + (1/2) a t^2", "dx is the change in position."),
        Formula("velocity-squared", "physics", "Velocity and displacement", "v^2 = v0^2 + 2 a dx", "Useful when time is not known."),
        Formula("newtons-second-law", "physics", "Newton's second law", "F_net = m a", "Force is in newtons when mass is in kg and acceleration in m/s^2."),
        Formula("weight", "physics", "Weight", "W = m g", "Near Earth, g is about 9.8 m/s^2."),
        Formula("work", "physics", "Work", "W = F d cos(theta)", "Only the force component along the displacement does work."),
        Formula("power", "physics", "Power", "P = W / t", "The rate at which work is done."),
        Formula("kinetic-energy", "physics", "Kinetic energy", "K = (1/2) m v^2", "Energy of motion, in joules."),
        Formula("gravitational-potential-energy", "physics", "Gravitational potential energy", "U = m g h", "h is the height above the reference level."),
        Formula("momentum", "physics", "Momentum", "p = m v", "A vector with the same direction as velocity."),
        Formula("impulse", "physics", "Impulse", "J = F dt = dp", "Impulse equals the change in momentum."),
        Formula("ohms-law", "physics", "Ohm's law", "V = I R", "V in volts, I in amperes, R in ohms."),
        Formula("electrical-power", "physics", "Electrical power", "P = I V = V^2 / R", "The second form uses Ohm's law to replace I."),
        Formula("wave-speed", "physics", "Wave speed", "v = f lambda", "f is frequency and lambda is wavelength."),
        Formula("period-frequency", "physics", "Period and frequency", "T = 1 / f", "Period is seconds per cycle; frequency is cycles per second."),
        Formula("lens-equation", "physics", "Thin lens equation", "1/f = 1/do + 1/di", "do is object distance and di is image distance."),
        Formula("heat-energy", "physics", "Heat energy", "q = m c dT", "c is specific heat capacity and dT is the temperature change."),
        Formula("ap-unit-hertz", "chemistry", "Hertz", "1 hertz = 1 s^-1", "AP Chemistry unit conversion: frequency is per second."),
        Formula("ap-unit-pressure", "chemistry", "Pressure conversion", "1 atm = 760 mm Hg = 760 torr", "AP Chemistry unit conversion for pressure."),
        Formula("ap-unit-kelvin", "chemistry", "Kelvin from Celsius", "K = °C + 273.15", "AP Chemistry unit conversion for temperature."),
        Formula("ap-unit-volt", "chemistry", "Volt", "1 volt = 1 joule/coulomb", "AP Chemistry unit conversion for electric potential."),
        Formula("ap-unit-ampere", "chemistry", "Ampere", "1 ampere = 1 coulomb/second", "AP Chemistry unit conversion for current."),
        Formula("energy-frequency", "chemistry", "Energy of a photon", "E = hν", "h is Planck's constant; nu is frequency."),
        Formula("light-wave", "chemistry", "Speed of light", "c = λν", "c is the speed of light; lambda is wavelength and nu is frequency."),
        Formula("coulomb-law", "chemistry", "Coulombic force", "F_coulombic ∝ q1 q2 / r^2", "Proportional to the product of the charges and inversely proportional to the square of their separation."),
        Formula("combined-gas-law", "chemistry", "Combined gas law", "P1 V1 / T1 = P2 V2 / T2", "For a fixed amount of gas."),
        Formula("ideal-gas-law", "chemistry", "Ideal gas law", "P V = n R T", "Use R = 8.314 J/(mol K) or 0.08206 L atm/(mol K); T is kelvin."),
        Formula("mole-fraction", "chemistry", "Mole fraction and partial pressure", "P_A = P_total X_A", "X_A = moles A / total moles."),
        Formula("partial-pressures", "chemistry", "Dalton's law of partial pressures", "P_total = P_A + P_B + P_C + ...", "For a mixture of nonreacting gases."),
        Formula("moles-from-mass", "chemistry", "Moles from mass", "n = m / M", "m is mass in grams and M is molar mass in g/mol."),
        Formula("density", "chemistry", "Density", "D = m / V", "Common units are g/mL or g/cm^3 for liquids and solids."),
        Formula("kinetic-energy-chemistry", "chemistry", "Kinetic energy", "KE = (1/2) m v^2", "For a particle of mass m moving at speed v."),
        Formula("molarity", "chemistry", "Molarity", "M = n_solute / L_solution", "Moles of solute per litre of solution."),
        Formula("beer-lambert", "chemistry", "Beer-Lambert law", "A = εbc", "epsilon is molar absorptivity, b is path length and c is concentration."),
        Formula("zero-order-integrated", "chemistry", "Zero-order integrated rate law", "[A]_t - [A]_0 = -k t", "k is the rate constant and t is time."),
        Formula("first-order-integrated", "chemistry", "First-order integrated rate law", "ln[A]_t - ln[A]_0 = -k t", "A plot of ln[A] against time is linear with slope -k."),
        Formula("second-order-integrated", "chemistry", "Second-order integrated rate law", "1 / [A]_t - 1 / [A]_0 = k t", "A plot of 1/[A] against time is linear with slope k."),
        Formula("first-order-half-life", "chemistry", "First-order half-life", "t_1/2 = 0.693 / k", "The half-life of a first-order reaction is independent of concentration."),
        Formula("equilibrium-kc", "chemistry", "Equilibrium constant Kc", "K_c = [C]^c [D]^d / ([A]^a [B]^b)", "For a A + b B <-> c C + d D, using molar concentrations."),
        Formula("equilibrium-kp", "chemistry", "Equilibrium constant Kp", "K_p = (P_C)^c (P_D)^d / ((P_A)^a (P_B)^b)", "The same reaction written with gas partial pressures."),
        Formula("water-ion-product", "chemistry", "Ion-product constant for water", "K_w = [H3O+][OH-] = 1.0 x 10^-14 at 25 °C", "At 25 °C, K_w is 1.0 x 10^-14."),
        Formula("pkw", "chemistry", "pKw and pH plus pOH", "pK_w = 14 = pH + pOH at 25 °C", "At 25 °C, pH + pOH = 14."),
        Formula("ph", "chemistry", "pH", "pH = -log[H3O+]", "At 25 °C, pH + pOH = 14."),
        Formula("poh", "chemistry", "pOH", "pOH = -log[OH-]", "At 25 °C, pH + pOH = 14."),
        Formula("ka", "chemistry", "Acid dissociation constant", "K_a = [H3O+][A-] / [HA]", "For the dissociation of a weak acid HA."),
        Formula("kb", "chemistry", "Base dissociation constant", "K_b = [OH-][HB+] / [B]", "For the reaction of a weak base B with water."),
        Formula("pka-pkb", "chemistry", "pKa and pKb", "pK_a = -log K_a; pK_b = -log K_b", "The negative logarithm of the acid or base dissociation constant."),
        Formula("kw-ka-kb", "chemistry", "Ka, Kb and Kw", "K_w = K_a x K_b; pK_w = pK_a + pK_b", "For a conjugate acid-base pair at the same temperature."),
        Formula("henderson-hasselbalch", "chemistry", "Henderson-Hasselbalch", "pH = pK_a + log([A-] / [HA])", "For a buffer made from a weak acid and its conjugate base."),
        Formula("calorimetry", "chemistry", "Heat transferred", "q = m c ΔT", "c is specific heat capacity and deltaT is the temperature change."),
        Formula("enthalpy-of-reaction", "chemistry", "Standard enthalpy of reaction", "ΔH°_reaction = Σ ΔH°_f products - Σ ΔH°_f reactants", "Use standard enthalpies of formation."),
        Formula("entropy-of-reaction", "chemistry", "Standard entropy of reaction", "ΔS°_reaction = Σ S° products - Σ S° reactants", "Use standard entropies."),
        Formula("gibbs-of-reaction", "chemistry", "Standard Gibbs free energy of reaction", "ΔG°_reaction = Σ ΔG°_f products - Σ ΔG°_f reactants", "Use standard Gibbs free energies of formation."),
        Formula("gibbs-temperature", "chemistry", "Gibbs free energy and temperature", "ΔG° = ΔH° - T ΔS°", "T is the temperature in kelvin."),
        Formula("gibbs-equilibrium", "chemistry", "Gibbs free energy and K", "ΔG° = -R T ln K", "R is the gas constant and K is the equilibrium constant."),
        Formula("gibbs-electrochemical", "chemistry", "Gibbs free energy and cell potential", "ΔG° = -n F E°", "n is moles of electrons, F is Faraday's constant and E° is standard potential."),
        Formula("current", "chemistry", "Current", "I = q / t", "Current in amperes, charge in coulombs and time in seconds."),
        Formula("nernst", "chemistry", "Nernst equation", "E_cell = E°_cell - (R T / n F) ln Q", "Q is the reaction quotient."),
        Formula("percent-yield", "chemistry", "Percent yield", "% yield = (actual / theoretical) x 100", "Both masses must be in the same unit."),
        Formula("percent-composition", "chemistry", "Percent composition", "% element = (mass of element / molar mass) x 100", "The mass of the element is taken from one mole of the compound."),
        Formula("dilution", "chemistry", "Dilution", "M1 V1 = M2 V2", "Moles of solute stay the same when a solution is diluted."),
        Formula("hardy-weinberg", "biology", "Hardy-Weinberg equilibrium", "p^2 + 2pq + q^2 = 1", "p + q = 1; p^2 and q^2 are homozygote frequencies."),
        Formula("magnification", "biology", "Magnification", "magnification = image size / actual size", "Keep image and actual size in the same unit."),
        Formula("surface-area-volume", "biology", "Surface area to volume ratio", "ratio = surface area / volume", "Smaller cells generally have a larger ratio."),
        Formula("maple-aneurysm", "biology", "Cardiac output", "CO = heart rate x stroke volume", "Heart rate in beats per minute and stroke volume in litres per beat."),
        Formula("water-potential", "biology", "Water potential", "psi = psi_s + psi_p", "psi_s is solute potential and psi_p is pressure potential."),
    )

    val CONSTANTS: List<Constant> = listOf(
        Constant("speed-of-light", "c", "Speed of light in vacuum", "2.998 x 10^8", "m/s"),
        Constant("gravity", "g", "Standard gravity", "9.807", "m/s^2"),
        Constant("gravitational-constant", "G", "Gravitational constant", "6.674 x 10^-11", "N m^2/kg^2"),
        Constant("planck", "h", "Planck constant", "6.626 x 10^-34", "J s"),
        Constant("avogadro", "N_A", "Avogadro constant", "6.022 x 10^23", "1/mol"),
        Constant("gas-constant", "R", "Ideal gas constant", "8.314", "J/(mol K)"),
        Constant("gas-constant-atm", "R", "Ideal gas constant (L atm)", "0.08206", "L atm/(mol K)"),
        Constant("boltzmann", "k_B", "Boltzmann constant", "1.381 x 10^-23", "J/K"),
        Constant("electron-charge", "e", "Elementary charge", "1.602 x 10^-19", "C"),
        Constant("electron-mass", "m_e", "Electron mass", "9.109 x 10^-31", "kg"),
        Constant("proton-mass", "m_p", "Proton mass", "1.673 x 10^-27", "kg"),
        Constant("standard-atmosphere", "atm", "Standard atmosphere", "101325", "Pa"),
        Constant("celsius-zero", "0 °C", "Celsius zero in kelvin", "273.15", "K"),
        Constant("faraday", "F", "Faraday's constant", "96,485", "C/mol e-"),
        Constant("molar-volume-stp", "V_m", "Molar volume of an ideal gas at STP", "22.4", "L/mol"),
        Constant("water-ion-product", "K_w", "Ion-product constant for water", "1.0 x 10^-14", "at 25 °C"),
        Constant("stp-temperature", "T_STP", "Standard temperature", "273.15", "K"),
        Constant("stp-pressure", "P_STP", "Standard pressure", "1.0", "atm"),
        Constant("earth-mass", "M_E", "Earth mass", "5.972 x 10^24", "kg"),
        Constant("earth-radius", "R_E", "Earth mean radius", "6.371 x 10^6", "m"),
    )

    val ELEMENTS: List<Element> = listOf(
        Element(1, "H", "Hydrogen", "1.008", "nonmetal", 1, 1, "s"),
        Element(2, "He", "Helium", "4.00", "noble", 18, 1, "s"),
        Element(3, "Li", "Lithium", "6.94", "alkali", 1, 2, "s"),
        Element(4, "Be", "Beryllium", "9.01", "alkaline", 2, 2, "s"),
        Element(5, "B", "Boron", "10.81", "metalloid", 13, 2, "p"),
        Element(6, "C", "Carbon", "12.01", "nonmetal", 14, 2, "p"),
        Element(7, "N", "Nitrogen", "14.01", "nonmetal", 15, 2, "p"),
        Element(8, "O", "Oxygen", "16.00", "nonmetal", 16, 2, "p"),
        Element(9, "F", "Fluorine", "19.00", "halogen", 17, 2, "p"),
        Element(10, "Ne", "Neon", "20.18", "noble", 18, 2, "p"),
        Element(11, "Na", "Sodium", "22.99", "alkali", 1, 3, "s"),
        Element(12, "Mg", "Magnesium", "24.30", "alkaline", 2, 3, "s"),
        Element(13, "Al", "Aluminium", "26.98", "post", 13, 3, "p"),
        Element(14, "Si", "Silicon", "28.09", "metalloid", 14, 3, "p"),
        Element(15, "P", "Phosphorus", "30.97", "nonmetal", 15, 3, "p"),
        Element(16, "S", "Sulfur", "32.06", "nonmetal", 16, 3, "p"),
        Element(17, "Cl", "Chlorine", "35.45", "halogen", 17, 3, "p"),
        Element(18, "Ar", "Argon", "39.95", "noble", 18, 3, "p"),
        Element(19, "K", "Potassium", "39.10", "alkali", 1, 4, "s"),
        Element(20, "Ca", "Calcium", "40.08", "alkaline", 2, 4, "s"),
        Element(21, "Sc", "Scandium", "44.96", "transition", 3, 4, "d"),
        Element(22, "Ti", "Titanium", "47.87", "transition", 4, 4, "d"),
        Element(23, "V", "Vanadium", "50.94", "transition", 5, 4, "d"),
        Element(24, "Cr", "Chromium", "52.00", "transition", 6, 4, "d"),
        Element(25, "Mn", "Manganese", "54.94", "transition", 7, 4, "d"),
        Element(26, "Fe", "Iron", "55.85", "transition", 8, 4, "d"),
        Element(27, "Co", "Cobalt", "58.93", "transition", 9, 4, "d"),
        Element(28, "Ni", "Nickel", "58.69", "transition", 10, 4, "d"),
        Element(29, "Cu", "Copper", "63.55", "transition", 11, 4, "d"),
        Element(30, "Zn", "Zinc", "65.38", "transition", 12, 4, "d"),
        Element(31, "Ga", "Gallium", "69.72", "post", 13, 4, "p"),
        Element(32, "Ge", "Germanium", "72.63", "metalloid", 14, 4, "p"),
        Element(33, "As", "Arsenic", "74.92", "metalloid", 15, 4, "p"),
        Element(34, "Se", "Selenium", "78.97", "nonmetal", 16, 4, "p"),
        Element(35, "Br", "Bromine", "79.90", "halogen", 17, 4, "p"),
        Element(36, "Kr", "Krypton", "83.80", "noble", 18, 4, "p"),
        Element(37, "Rb", "Rubidium", "85.47", "alkali", 1, 5, "s"),
        Element(38, "Sr", "Strontium", "87.62", "alkaline", 2, 5, "s"),
        Element(39, "Y", "Yttrium", "88.91", "transition", 3, 5, "d"),
        Element(40, "Zr", "Zirconium", "91.22", "transition", 4, 5, "d"),
        Element(41, "Nb", "Niobium", "92.91", "transition", 5, 5, "d"),
        Element(42, "Mo", "Molybdenum", "95.95", "transition", 6, 5, "d"),
        Element(43, "Tc", "Technetium", "", "transition", 7, 5, "d"),
        Element(44, "Ru", "Ruthenium", "101.07", "transition", 8, 5, "d"),
        Element(45, "Rh", "Rhodium", "102.91", "transition", 9, 5, "d"),
        Element(46, "Pd", "Palladium", "106.42", "transition", 10, 5, "d"),
        Element(47, "Ag", "Silver", "107.87", "transition", 11, 5, "d"),
        Element(48, "Cd", "Cadmium", "112.41", "transition", 12, 5, "d"),
        Element(49, "In", "Indium", "114.82", "post", 13, 5, "p"),
        Element(50, "Sn", "Tin", "118.71", "post", 14, 5, "p"),
        Element(51, "Sb", "Antimony", "121.76", "metalloid", 15, 5, "p"),
        Element(52, "Te", "Tellurium", "127.60", "metalloid", 16, 5, "p"),
        Element(53, "I", "Iodine", "126.90", "halogen", 17, 5, "p"),
        Element(54, "Xe", "Xenon", "131.29", "noble", 18, 5, "p"),
        Element(55, "Cs", "Caesium", "132.91", "alkali", 1, 6, "s"),
        Element(56, "Ba", "Barium", "137.33", "alkaline", 2, 6, "s"),
        Element(57, "La", "Lanthanum", "138.91", "lanthanide", 3, 6, "f"),
        Element(58, "Ce", "Cerium", "140.12", "lanthanide", 3, 6, "f"),
        Element(59, "Pr", "Praseodymium", "140.91", "lanthanide", 3, 6, "f"),
        Element(60, "Nd", "Neodymium", "144.24", "lanthanide", 3, 6, "f"),
        Element(61, "Pm", "Promethium", "", "lanthanide", 3, 6, "f"),
        Element(62, "Sm", "Samarium", "150.36", "lanthanide", 3, 6, "f"),
        Element(63, "Eu", "Europium", "151.97", "lanthanide", 3, 6, "f"),
        Element(64, "Gd", "Gadolinium", "157.25", "lanthanide", 3, 6, "f"),
        Element(65, "Tb", "Terbium", "158.93", "lanthanide", 3, 6, "f"),
        Element(66, "Dy", "Dysprosium", "162.50", "lanthanide", 3, 6, "f"),
        Element(67, "Ho", "Holmium", "164.93", "lanthanide", 3, 6, "f"),
        Element(68, "Er", "Erbium", "167.26", "lanthanide", 3, 6, "f"),
        Element(69, "Tm", "Thulium", "168.93", "lanthanide", 3, 6, "f"),
        Element(70, "Yb", "Ytterbium", "173.05", "lanthanide", 3, 6, "f"),
        Element(71, "Lu", "Lutetium", "174.97", "lanthanide", 3, 6, "f"),
        Element(72, "Hf", "Hafnium", "178.49", "transition", 4, 6, "d"),
        Element(73, "Ta", "Tantalum", "180.95", "transition", 5, 6, "d"),
        Element(74, "W", "Tungsten", "183.84", "transition", 6, 6, "d"),
        Element(75, "Re", "Rhenium", "186.21", "transition", 7, 6, "d"),
        Element(76, "Os", "Osmium", "190.23", "transition", 8, 6, "d"),
        Element(77, "Ir", "Iridium", "192.22", "transition", 9, 6, "d"),
        Element(78, "Pt", "Platinum", "195.08", "transition", 10, 6, "d"),
        Element(79, "Au", "Gold", "196.97", "transition", 11, 6, "d"),
        Element(80, "Hg", "Mercury", "200.59", "transition", 12, 6, "d"),
        Element(81, "Tl", "Thallium", "204.38", "post", 13, 6, "p"),
        Element(82, "Pb", "Lead", "207.2", "post", 14, 6, "p"),
        Element(83, "Bi", "Bismuth", "208.98", "post", 15, 6, "p"),
        Element(84, "Po", "Polonium", "", "post", 16, 6, "p"),
        Element(85, "At", "Astatine", "", "halogen", 17, 6, "p"),
        Element(86, "Rn", "Radon", "", "noble", 18, 6, "p"),
        Element(87, "Fr", "Francium", "", "alkali", 1, 7, "s"),
        Element(88, "Ra", "Radium", "", "alkaline", 2, 7, "s"),
        Element(89, "Ac", "Actinium", "", "actinide", 3, 7, "f"),
        Element(90, "Th", "Thorium", "232.04", "actinide", 3, 7, "f"),
        Element(91, "Pa", "Protactinium", "231.04", "actinide", 3, 7, "f"),
        Element(92, "U", "Uranium", "238.03", "actinide", 3, 7, "f"),
        Element(93, "Np", "Neptunium", "", "actinide", 3, 7, "f"),
        Element(94, "Pu", "Plutonium", "", "actinide", 3, 7, "f"),
        Element(95, "Am", "Americium", "", "actinide", 3, 7, "f"),
        Element(96, "Cm", "Curium", "", "actinide", 3, 7, "f"),
        Element(97, "Bk", "Berkelium", "", "actinide", 3, 7, "f"),
        Element(98, "Cf", "Californium", "", "actinide", 3, 7, "f"),
        Element(99, "Es", "Einsteinium", "", "actinide", 3, 7, "f"),
        Element(100, "Fm", "Fermium", "", "actinide", 3, 7, "f"),
        Element(101, "Md", "Mendelevium", "", "actinide", 3, 7, "f"),
        Element(102, "No", "Nobelium", "", "actinide", 3, 7, "f"),
        Element(103, "Lr", "Lawrencium", "", "actinide", 3, 7, "f"),
        Element(104, "Rf", "Rutherfordium", "", "transition", 4, 7, "d"),
        Element(105, "Db", "Dubnium", "", "transition", 5, 7, "d"),
        Element(106, "Sg", "Seaborgium", "", "transition", 6, 7, "d"),
        Element(107, "Bh", "Bohrium", "", "transition", 7, 7, "d"),
        Element(108, "Hs", "Hassium", "", "transition", 8, 7, "d"),
        Element(109, "Mt", "Meitnerium", "", "transition", 9, 7, "d"),
        Element(110, "Ds", "Darmstadtium", "", "transition", 10, 7, "d"),
        Element(111, "Rg", "Roentgenium", "", "transition", 11, 7, "d"),
        Element(112, "Cn", "Copernicium", "", "transition", 12, 7, "d"),
        Element(113, "Nh", "Nihonium", "", "post", 13, 7, "p"),
        Element(114, "Fl", "Flerovium", "", "post", 14, 7, "p"),
        Element(115, "Mc", "Moscovium", "", "post", 15, 7, "p"),
        Element(116, "Lv", "Livermorium", "", "post", 16, 7, "p"),
        Element(117, "Ts", "Tennessine", "", "halogen", 17, 7, "p"),
        Element(118, "Og", "Oganesson", "", "noble", 18, 7, "p"),
    )

    val ELEMENT_CATEGORIES: List<ElementCategory> = listOf(
        ElementCategory("alkali", "Alkali metal"),
        ElementCategory("alkaline", "Alkaline earth metal"),
        ElementCategory("transition", "Transition metal"),
        ElementCategory("post", "Post-transition metal"),
        ElementCategory("metalloid", "Metalloid"),
        ElementCategory("nonmetal", "Nonmetal"),
        ElementCategory("halogen", "Halogen"),
        ElementCategory("noble", "Noble gas"),
        ElementCategory("lanthanide", "Lanthanide"),
        ElementCategory("actinide", "Actinide"),
    )

    val UNIT_CIRCLE: List<UnitCircleRow> = listOf(
        UnitCircleRow(0, "0", "0", "1", "0"),
        UnitCircleRow(30, "π/6", "1/2", "√3/2", "√3/3"),
        UnitCircleRow(45, "π/4", "√2/2", "√2/2", "1"),
        UnitCircleRow(60, "π/3", "√3/2", "1/2", "√3"),
        UnitCircleRow(90, "π/2", "1", "0", "undefined"),
        UnitCircleRow(120, "2π/3", "√3/2", "−1/2", "−√3"),
        UnitCircleRow(135, "3π/4", "√2/2", "−√2/2", "−1"),
        UnitCircleRow(150, "5π/6", "1/2", "−√3/2", "−√3/3"),
        UnitCircleRow(180, "π", "0", "−1", "0"),
        UnitCircleRow(210, "7π/6", "−1/2", "−√3/2", "√3/3"),
        UnitCircleRow(225, "5π/4", "−√2/2", "−√2/2", "1"),
        UnitCircleRow(240, "4π/3", "−√3/2", "−1/2", "√3"),
        UnitCircleRow(270, "3π/2", "−1", "0", "undefined"),
        UnitCircleRow(300, "5π/3", "−√3/2", "1/2", "−√3"),
        UnitCircleRow(315, "7π/4", "−√2/2", "√2/2", "−1"),
        UnitCircleRow(330, "11π/6", "−1/2", "√3/2", "−√3/3"),
    )

    val TRIG_IDENTITIES: List<TrigGroup> = listOf(
        TrigGroup("Pythagorean", listOf(
            TrigIdentity("Pythagorean identity", "sin²θ + cos²θ = 1"),
            TrigIdentity("With tangent", "1 + tan²θ = sec²θ"),
            TrigIdentity("With cotangent", "1 + cot²θ = csc²θ"),
        )),
        TrigGroup("Reciprocal and quotient", listOf(
            TrigIdentity("Secant", "sec θ = 1 / cos θ"),
            TrigIdentity("Cosecant", "csc θ = 1 / sin θ"),
            TrigIdentity("Cotangent", "cot θ = 1 / tan θ = cos θ / sin θ"),
            TrigIdentity("Tangent", "tan θ = sin θ / cos θ"),
        )),
        TrigGroup("Sum and difference", listOf(
            TrigIdentity("Sine of a sum", "sin(α + β) = sin α cos β + cos α sin β"),
            TrigIdentity("Sine of a difference", "sin(α − β) = sin α cos β − cos α sin β"),
            TrigIdentity("Cosine of a sum", "cos(α + β) = cos α cos β − sin α sin β"),
            TrigIdentity("Cosine of a difference", "cos(α − β) = cos α cos β + sin α sin β"),
            TrigIdentity("Tangent of a sum", "tan(α + β) = (tan α + tan β) / (1 − tan α tan β)"),
        )),
        TrigGroup("Double angle", listOf(
            TrigIdentity("Sine", "sin 2θ = 2 sin θ cos θ"),
            TrigIdentity("Cosine", "cos 2θ = cos²θ − sin²θ = 1 − 2 sin²θ = 2 cos²θ − 1"),
            TrigIdentity("Tangent", "tan 2θ = 2 tan θ / (1 − tan²θ)"),
        )),
        TrigGroup("Triangle rules", listOf(
            TrigIdentity("Law of sines", "a / sin A = b / sin B = c / sin C"),
            TrigIdentity("Law of cosines", "c² = a² + b² − 2ab cos C"),
            TrigIdentity("Area of a triangle", "Area = ½ ab sin C"),
        )),
    )

    val CODONS: List<Codon> = listOf(
        Codon("UUU", "F", "Phenylalanine", false),
        Codon("UUC", "F", "Phenylalanine", false),
        Codon("UUA", "L", "Leucine", false),
        Codon("UUG", "L", "Leucine", false),
        Codon("UCU", "S", "Serine", false),
        Codon("UCC", "S", "Serine", false),
        Codon("UCA", "S", "Serine", false),
        Codon("UCG", "S", "Serine", false),
        Codon("UAU", "Y", "Tyrosine", false),
        Codon("UAC", "Y", "Tyrosine", false),
        Codon("UAA", "*", "Stop", true),
        Codon("UAG", "*", "Stop", true),
        Codon("UGU", "C", "Cysteine", false),
        Codon("UGC", "C", "Cysteine", false),
        Codon("UGA", "*", "Stop", true),
        Codon("UGG", "W", "Tryptophan", false),
        Codon("CUU", "L", "Leucine", false),
        Codon("CUC", "L", "Leucine", false),
        Codon("CUA", "L", "Leucine", false),
        Codon("CUG", "L", "Leucine", false),
        Codon("CCU", "P", "Proline", false),
        Codon("CCC", "P", "Proline", false),
        Codon("CCA", "P", "Proline", false),
        Codon("CCG", "P", "Proline", false),
        Codon("CAU", "H", "Histidine", false),
        Codon("CAC", "H", "Histidine", false),
        Codon("CAA", "Q", "Glutamine", false),
        Codon("CAG", "Q", "Glutamine", false),
        Codon("CGU", "R", "Arginine", false),
        Codon("CGC", "R", "Arginine", false),
        Codon("CGA", "R", "Arginine", false),
        Codon("CGG", "R", "Arginine", false),
        Codon("AUU", "I", "Isoleucine", false),
        Codon("AUC", "I", "Isoleucine", false),
        Codon("AUA", "I", "Isoleucine", false),
        Codon("AUG", "M", "Methionine", false),
        Codon("ACU", "T", "Threonine", false),
        Codon("ACC", "T", "Threonine", false),
        Codon("ACA", "T", "Threonine", false),
        Codon("ACG", "T", "Threonine", false),
        Codon("AAU", "N", "Asparagine", false),
        Codon("AAC", "N", "Asparagine", false),
        Codon("AAA", "K", "Lysine", false),
        Codon("AAG", "K", "Lysine", false),
        Codon("AGU", "S", "Serine", false),
        Codon("AGC", "S", "Serine", false),
        Codon("AGA", "R", "Arginine", false),
        Codon("AGG", "R", "Arginine", false),
        Codon("GUU", "V", "Valine", false),
        Codon("GUC", "V", "Valine", false),
        Codon("GUA", "V", "Valine", false),
        Codon("GUG", "V", "Valine", false),
        Codon("GCU", "A", "Alanine", false),
        Codon("GCC", "A", "Alanine", false),
        Codon("GCA", "A", "Alanine", false),
        Codon("GCG", "A", "Alanine", false),
        Codon("GAU", "D", "Aspartic acid", false),
        Codon("GAC", "D", "Aspartic acid", false),
        Codon("GAA", "E", "Glutamic acid", false),
        Codon("GAG", "E", "Glutamic acid", false),
        Codon("GGU", "G", "Glycine", false),
        Codon("GGC", "G", "Glycine", false),
        Codon("GGA", "G", "Glycine", false),
        Codon("GGG", "G", "Glycine", false),
    )

    val PUNNETT_GENOTYPES = listOf("AA", "Aa", "aa")

    private fun normalize(value: String): String = value.lowercase().replace(Regex("\\s+"), " ").trim()

    fun searchFormulas(query: String, subject: String = "all"): List<Formula> {
        val q = normalize(query)
        val wanted = normalize(subject)
        return FORMULAS.filter { item ->
            (wanted.isEmpty() || wanted == "all" || normalize(item.subject) == wanted) &&
                (q.isEmpty() || listOf(item.name, item.formula, item.note, item.subject, item.id)
                    .any { normalize(it).contains(q) })
        }
    }

    fun searchConstants(query: String): List<Constant> {
        val q = normalize(query)
        if (q.isEmpty()) return CONSTANTS
        return CONSTANTS.filter { item ->
            listOf(item.symbol, item.name, item.value, item.unit).any { normalize(it).contains(q) }
        }
    }

    fun searchElements(query: String): List<Element> {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return ELEMENTS
        return ELEMENTS.filter { el ->
            listOf(el.z.toString(), el.symbol, el.name, el.category).any { it.lowercase().contains(q) }
        }
    }

    fun elementBySymbol(symbol: String): Element? =
        ELEMENTS.firstOrNull { it.symbol.equals(symbol.trim(), ignoreCase = true) }

    fun categoryLabel(id: String): String =
        ELEMENT_CATEGORIES.firstOrNull { it.id == id }?.label ?: id

    fun codonEntry(codon: String): Codon? {
        val text = codon.trim().uppercase().replace('T', 'U')
        return CODONS.firstOrNull { it.codon == text }
    }

    fun searchCodons(query: String): List<Codon> {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return CODONS
        return CODONS.filter {
            it.codon.lowercase().contains(q) ||
                it.aminoAcid.lowercase().contains(q) ||
                it.code.lowercase() == q
        }
    }

    fun normalizeGenotype(value: String): String {
        val text = value.trim()
        if (PUNNETT_GENOTYPES.contains(text)) return text
        val letters = text.filter { it == 'A' || it == 'a' }
        if (letters.length != 2) return "Aa"
        return when (letters.count { it == 'A' }) {
            2 -> "AA"
            1 -> "Aa"
            else -> "aa"
        }
    }

    fun punnettSquare(parentA: String, parentB: String): Punnett {
        val a = normalizeGenotype(parentA)
        val b = normalizeGenotype(parentB)
        val cells = mutableListOf<String>()
        for (left in listOf(a[0], a[1])) {
            for (right in listOf(b[0], b[1])) {
                cells += listOf(left.toString(), right.toString()).sorted().joinToString("")
            }
        }
        val counts = linkedMapOf("AA" to 0, "Aa" to 0, "aa" to 0)
        for (cell in cells) counts[cell] = (counts[cell] ?: 0) + 1
        val total = cells.size
        return Punnett(
            parentA = a,
            parentB = b,
            cells = cells,
            counts = counts,
            total = total,
            ratio = "${counts["AA"]}:${counts["Aa"]}:${counts["aa"]}",
            dominant = (counts["AA"] ?: 0) + (counts["Aa"] ?: 0),
            recessive = counts["aa"] ?: 0
        )
    }
}
