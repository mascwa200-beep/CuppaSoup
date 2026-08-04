package com.cuppasoup.tardis.ui

/** Static reference text for the Hints and Controls pages. */
object Content {

    class Entry(val title: String, val body: String)

    class Section(val name: String, val entries: List<Entry>)

    // ------------------------------------------------------------- controls

    /**
     * Two things are documented here and they are deliberately kept apart: how
     * you drive the phone, and how you drive the ship. The second list is the
     * lore-accurate one.
     */
    val controls: List<Section> = listOf(
        Section(
            "Handling", listOf(
                Entry(
                    "Walking",
                    "Left thumb anywhere on the left half of the screen puts a stick under it. Push it where you want to go. " +
                        "The stick appears where you touch, so you never have to look for it.\n\n" +
                        "Movement is relative to the camera, not the world. Push away from yourself and you walk away from the " +
                        "camera, whichever way it happens to be turned."
                ),
                Entry(
                    "Camera",
                    "ROTATE turns the view ninety degrees. There are four positions, like a fixed isometric camera on a hinge.\n\n" +
                        "ZOOM steps through three distances. Pinching also works anywhere in the world view.\n\n" +
                        "The camera is locked to your shoulder. There is no free-look — this is the angled, fixed-pitch view, and " +
                        "things do hide behind other things. That is the point of it."
                ),
                Entry(
                    "Interact",
                    "The round button on the right is USE. It lights up when there is something in reach: a console, a door, " +
                        "an artefact, a slate, a person, or an event that is happening right now.\n\n" +
                        "What it says on the button is what it will do. It never does two things."
                ),
                Entry(
                    "Sonic",
                    "SONIC scans everything within about eight tiles and reports what it finds in the ticker. It will pick out " +
                        "artefacts and lore slates through walls, which is the main reason to carry one.\n\n" +
                        "It does not open doors that are locked for a good reason, and it has never done wood."
                ),
                Entry(
                    "Run",
                    "Hold RUN while moving. You cover ground about seventy per cent faster and you are considerably more likely " +
                        "to be noticed, which matters more than it sounds like it does."
                ),
                Entry(
                    "Pausing and saving",
                    "MENU pauses everything. The game also writes a save whenever you land, whenever you take off, and when the " +
                        "app goes to the background, so closing the phone mid-corridor loses nothing."
                )
            )
        ),
        Section(
            "The Console", listOf(
                Entry(
                    "The Time Rotor",
                    "The glass column at the centre. It rises and falls when the ship is in flight and stands still when it is " +
                        "not. If it is moving and you did not set it moving, something else is flying her."
                ),
                Entry(
                    "The Handbrake",
                    "The blue lever. Left engaged, the ship materialises with the brakes on, which is what makes the noise. " +
                        "Release it and she lands silently — and considerably more accurately.\n\n" +
                        "Most pilots leave it on. There is an argument that the noise is the best bit."
                ),
                Entry(
                    "The Dematerialisation Lever",
                    "The big one. Throws the ship into the vortex once coordinates are set and there is artron energy to pay " +
                        "for it. Nothing happens without this."
                ),
                Entry(
                    "Coordinate Setting",
                    "Spatial coordinates are set from the destination list, temporal from the era list. Both accept a direct " +
                        "entry if you know what you want.\n\n" +
                        "The ship will get you close. How close depends on the handbrake, the stabilisers, and how much flying " +
                        "you have done."
                ),
                Entry(
                    "The Helmic Regulator",
                    "Steers the ship through the vortex. Set it before you leave; you fly it during the crossing. Off-centre " +
                        "and you drift, and where you drift to is not always on the list."
                ),
                Entry(
                    "The Directional Stabilisers",
                    "Keep the ship pointed at the coordinates you set. Switch them off and she is markedly less predictable — " +
                        "cheaper in some ways, expensive in others."
                ),
                Entry(
                    "The Fast Return Switch",
                    "Takes you back to the last place you left. Costs almost nothing. It has been known to stick, and when it " +
                        "sticks it keeps going back, and back, and back."
                ),
                Entry(
                    "The Randomiser",
                    "Fitted to make the ship's next destination genuinely unpredictable, including to whoever is aboard. " +
                        "Coordinates are ignored entirely. It is cheaper than navigating, and it is how most of the good places " +
                        "get found."
                ),
                Entry(
                    "The Zig-Zag Plotter",
                    "Lays in a deliberately untraceable course. Costs more artron for the same journey. Worth it if you would " +
                        "rather not be followed, which is a decision you get to make for yourself here."
                ),
                Entry(
                    "The Chameleon Circuit",
                    "Should make the exterior blend in with wherever it lands. It is broken. It has been broken since 1963 and " +
                        "the ship prefers it that way.\n\n" +
                        "It can be repaired at a rift, and it will break again. While it works you can choose the shell."
                ),
                Entry(
                    "The Scanner",
                    "Shows the outside on the wall of the console room. Tells you where you are, when you are, and whether the " +
                        "air is breathable before you open the door."
                ),
                Entry(
                    "The Door Control",
                    "Opens the outer doors from the console. They can be locked from here too, which is occasionally the whole " +
                        "of a plan."
                ),
                Entry(
                    "The Cloister Bell",
                    "Not a control. A warning. It rings for impending catastrophe and nothing less, and when you hear it you " +
                        "will not need this page to tell you what it means."
                ),
                Entry(
                    "The Jettison Control",
                    "Ejects a room from the interior and converts its mass to thrust. It is a genuine emergency measure and the " +
                        "room does not come back.\n\n" +
                        "If you are ever stranded with no artron energy, this is the way out. It will cost you a room you liked."
                )
            )
        )
    )

    // ---------------------------------------------------------------- hints

    val hints: List<Section> = listOf(
        Section(
            "Getting Started", listOf(
                Entry(
                    "You start in the console room",
                    "Walk to the central column and press USE. That opens the flight controls: somewhere to go, a time to go " +
                        "to, and a lever to throw.\n\n" +
                        "There is no story and nothing is chasing you. Go and look at things."
                ),
                Entry(
                    "Set a place and a time",
                    "SPACE picks the where — over a thousand of them, searchable by name, system or faction. TIME picks the " +
                        "when, from the first light of the universe to the very end of it.\n\n" +
                        "You can also type a year directly. Any year. It will take you there."
                ),
                Entry(
                    "The randomiser is your friend",
                    "If you do not know where to start, switch on the randomiser and throw the lever. It is cheaper than " +
                        "navigating and it is genuinely random.\n\n" +
                        "Most of the best places in the catalogue were never chosen deliberately by anyone."
                ),
                Entry(
                    "Watch the artron gauge",
                    "Every flight costs energy. Distance in space is cheap. Distance in time is not — a jump of a hundred " +
                        "million years costs many times a jump of a hundred years.\n\n" +
                        "Land on a rift and you refuel. Jettison a room and you get energy back the hard way."
                ),
                Entry(
                    "If you are stranded",
                    "No artron, nowhere to go? Open the flight controls and jettison a room. You will lose it permanently and " +
                        "you will get enough energy for a short hop.\n\n" +
                        "Hop somewhere with a rift and refuel properly."
                )
            )
        ),
        Section(
            "Out There", listOf(
                Entry(
                    "Events are the point",
                    "Every landing seeds one to four events: things that happen at a place and a time while you are standing " +
                        "in it. The ticker tells you when one starts and the marker shows you where.\n\n" +
                        "Get to the marker while it is running and you have witnessed it. That is the whole verb of this game."
                ),
                Entry(
                    "Fixed points",
                    "Some events are pinned to a place and a date and they always happen: Pompeii in 79, the Titanic in 1912, " +
                        "Tranquility Base in 1969.\n\n" +
                        "You cannot change them. You were never able to. You can be there."
                ),
                Entry(
                    "Turn up at the wrong time on purpose",
                    "Every place in the catalogue has a lifespan. Arrive before it and you get bare ground. Arrive after and " +
                        "you get whatever is left.\n\n" +
                        "A city at its height, the same city four thousand years later, and the same site before anyone arrived " +
                        "are three completely different landings."
                ),
                Entry(
                    "Artefacts and slates",
                    "Small pale objects are artefacts — pick them up and they go in the journal. Slates are records left by " +
                        "somebody, and reading one tells you something about where you are.\n\n" +
                        "The sonic finds both through walls."
                ),
                Entry(
                    "Talk to people",
                    "Anyone standing about will say something. What they say depends on the century they are in and on whether " +
                        "they have heard of you.\n\n" +
                        "That second part is not a figure of speech."
                )
            )
        ),
        Section(
            "The Myth", listOf(
                Entry(
                    "They saw you",
                    "Land somewhere with people in it and there is a good chance you are seen. The ship is a bright blue box " +
                        "that arrives out of nothing and it is not subtle.\n\n" +
                        "Every sighting is recorded against that place, with the year."
                ),
                Entry(
                    "Come back later",
                    "This is the mechanic the whole game is built around. Return to the same place at a later date and the " +
                        "story has moved on without you.\n\n" +
                        "A century on it is a rumour. A thousand years on there are carvings. Ten thousand years on there is an " +
                        "order of priests and a building in the middle of town, and it is blue."
                ),
                Entry(
                    "Time does the work, not repetition",
                    "Landing twenty times in one afternoon builds far less than landing once and coming back in a thousand " +
                        "years. Stories need room to travel.\n\n" +
                        "Both together is how you get a religion."
                ),
                Entry(
                    "The century decides the shape",
                    "The same sighting becomes a god at tech level one, a folk tale at four, a newspaper curiosity at six, and " +
                        "a catalogued anomaly with a reference number at nine.\n\n" +
                        "Land in the Bronze Age and come back in the Fourth Empire to see the whole arc."
                ),
                Entry(
                    "Each place has its own legend",
                    "Twelve strands, assigned per place at the first sighting and fixed thereafter. Sanctuary, warning, " +
                        "trickster, physician, judge, ancestor, and others.\n\n" +
                        "Which one you get is luck. What you do with it is not."
                ),
                Entry(
                    "You can see what you did",
                    "The journal lists every place that remembers you, with the strand, the strength, and the year the story " +
                        "started.\n\n" +
                        "Nothing else in this game causes any of it."
                )
            )
        ),
        Section(
            "The Ship", listOf(
                Entry(
                    "It is bigger on the inside",
                    "Walk out of the console room and keep going. Corridors, roundels, and rooms off both sides — a library, a " +
                        "swimming pool, a cloister room, a wardrobe with several storeys.\n\n" +
                        "Over a hundred kinds of room, and each wing lays out differently."
                ),
                Entry(
                    "Going deeper",
                    "At the far end of every wing there is a grating in the floor. Stand on it and press USE and the ship gives " +
                        "you another wing.\n\n" +
                        "It will keep doing that. It is not going to run out."
                ),
                Entry(
                    "Redecorating",
                    "The desktop theme can be changed from the flight controls. Twenty of them, all with their own colours and " +
                        "their own console.\n\n" +
                        "New themes are found in the archive rooms while exploring."
                ),
                Entry(
                    "The shell",
                    "The chameleon circuit is broken, so she is a police box. Repair it at a rift and you can pick from every " +
                        "shape she has ever worn.\n\n" +
                        "It will break again. It always does."
                ),
                Entry(
                    "Jettisoning",
                    "A room ejected is a room gone. You get artron for it and the maximum capacity goes up slightly.\n\n" +
                        "It is meant to feel like a decision, not a resource."
                )
            )
        ),
        Section(
            "Small Print", listOf(
                Entry(
                    "Everything is generated",
                    "There are no image files in this game. Every tile, wall, tree, person and police box is drawn in code from " +
                        "the biome's palette when it is first needed, and then cached.\n\n" +
                        "That is why a thousand worlds across a hundred thousand years fits in a few megabytes."
                ),
                Entry(
                    "It is all deterministic",
                    "Places, eras, layouts and crowds come from seeds. The same coordinates always produce the same landing, " +
                        "on any device, forever.\n\n" +
                        "So you can go back to somewhere you liked and it is still there."
                ),
                Entry(
                    "Entirely offline",
                    "No network permission is requested and none is used. Nothing is uploaded, nothing is downloaded, and " +
                        "nothing is checked.\n\n" +
                        "It works in a tunnel, on a plane, or on a phone with no SIM in it."
                ),
                Entry(
                    "The soup",
                    "There is a Soup Kitchen in the ship and a Soup Pool somewhere in the corridors. Nobody is going to explain " +
                        "either of them."
                )
            )
        )
    )
}
