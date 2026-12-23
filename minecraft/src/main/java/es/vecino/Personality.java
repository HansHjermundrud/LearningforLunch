package es.vecino;

import java.util.Arrays;
import java.util.Collections;
import java.util.Random;

/** Authored reactions to confirmed events. No timers, lesson state or model calls. */
final class Personality {
    record Line(String pose, String es, String en) {}

    // Shuffle complete sets, preserving a consistent choice when a line is replayed.
    // Rotate subsequent sets so the starting point isn't always the same.
    private static final long SEED = new Random().nextLong();
    private static Line pick(int count, Line... lines) {
        int cycle = Math.floorDiv(count, lines.length);
        var deck = Arrays.asList(lines);
        var random = new Random(SEED ^ lines[0].es().hashCode());
        Collections.shuffle(deck,random);
        int offset = Math.floorMod(cycle,lines.length);
        return deck.get((Math.floorMod(count,lines.length) + offset) % lines.length);
    }

    static Line praise(int independentWins, boolean assisted, String style, String level, boolean jokes) {
        if(assisted) return pick(independentWins,
                new Line("hint","¡Eso es!", "That's it!"),
                new Line("hint","¡Ahí está!", "There it is!"),
                new Line("hint","Así, juntos.", "Together like that."),
                new Line("hint","¡Buen paso!", "Good step!"));
        if(style.equals("calm") || !jokes) return pick(independentWins,
                new Line("yes","Muy bien.", "Well done."),
                new Line("proud","Correcto.", "Correct."),
                new Line("yes","Exacto.", "Exactly."),
                new Line("proud","Así es.", "That's right."));
        if(independentWins==1) return new Line("wow","¡Sin pistas!", "No hints!");
        if(independentWins>0 && independentWins%10==0)
            return new Line("cheer","¡Otra decena!", "Ten more!");
        return pick(independentWins,
                new Line("yes","¡Eso es!", "That's it!"),
                new Line("wink","¡Qué bien!", "Nice one!"),
                new Line("proud","¡Así se hace!", "That's how!"),
                new Line("wow","¡Qué nivel!", "What skill!"),
                new Line("yes","¡Clavado!", "Nailed it!"),
                new Line("proud","¡Sin ayuda!", "Unaided!"),
                new Line("wink","¡Lo tienes!", "You've got it!"),
                level.equals("challenge") ? new Line("proud","¡Qué arte!", "What flair!")
                        : new Line("yes","¡Muy claro!", "So clear!"),
                style.equals("playful") ? new Line("tease","¡Punto para ti!", "Your point!")
                        : new Line("wow","¡Muy bien!", "Well done!"));
    }

    static Line respawn(int deaths, String style, String level) {
        boolean playful = style.equals("playful");
        boolean advanced = level.equals("challenge");
        if(deaths==0) return new Line("tease", "¡Ja, ja! ¿Taxi gratis?", "Ha ha! Free taxi?");
        return pick(deaths-1,
                new Line("relief", "¡Estás aquí! Yo no tenía miedo…", "You're here! I wasn't scared…"),
                new Line("sad", "¿Y mi postal del otro mundo?", "Where's my postcard from the other side?"),
                new Line("wink", "¡Otra vida! Vamos juntos.", "Another life! Let's go together."),
                new Line("panic", "¡Avísame antes! ¡Mi corazón!", "Warn me next time! My heart!"),
                new Line("laugh", "¡Ja, ja! Tú vuelves. Yo aplaudo.", "Ha ha! You come back. I clap."),
                new Line("shock", "¡Un fantasma! Ah, eres tú.", "A ghost! Oh, it's you."),
                new Line("proud", "¡Buen regreso! ¿Plan B?", "Nice comeback! Plan B?"),
                new Line("facepalm", "Lo del plan B… se me ha olvidado.", "About plan B… I forgot it."),
                new Line("relief", "¡Menos mal! Seguimos.", "What a relief! Let's keep going."),
                new Line("think", "¿Cuántas vidas tiene un gato?", "How many lives does a cat have?"),
                new Line("sleep", "Cinco minutos más… ¡Ah, hola!", "Five more minutes… Oh, hi!"),
                new Line("tease", "¡Ja, ja! ¿Ida y vuelta?", "Ha ha! A return ticket?"),
                new Line("pout", "¡Yo también quiero viajar gratis!", "I want to travel for free too!"),
                playful ? new Line("laugh", "¡Ja, ja! ¡Qué entrada tan dramática!", "Ha ha! What a dramatic entrance!")
                        : new Line("wow", "¡Ya estás de vuelta!", "You're back already!"),
                advanced ? new Line("laugh", "¡Qué arte! Ni en Cádiz se vuelve tan rápido.",
                                    "What style! Even in Cádiz we don't get back that fast.")
                         : new Line("wow", "¡Más rápido que el avión a Tromsø!", "Faster than the flight to Tromsø!"));
    }

    private static Line familiar(String id, int n, boolean playful) {
        return switch(id) {
            case "log" -> pick(n,
                    new Line("wink", "¡Más madera! ¿Me haces una silla?", "More wood! Will you make me a chair?"),
                    new Line("proud", "Con madera hacemos un barco.", "We can make a boat with wood."),
                    new Line("doubt", "¿Una casa de madera en Tromsø?", "A wooden house in Tromsø?"),
                    new Line("tease", "¡Ja, ja! Tú cortas madera. Yo miro.", "Ha ha! You chop wood. I watch."),
                    new Line("think", "Madera para la mesa… ¿y las patas?", "Wood for the table… what about the legs?"),
                    new Line("wow", "¡Madera! ¿Construimos un muelle?", "Wood! Shall we build a pier?"));
            case "stone" -> pick(n,
                    new Line("proud", "Piedra a piedra, un castillo.", "Stone by stone, a castle."),
                    new Line("facepalm", "Una cama de piedra. Mala idea.", "A stone bed. Bad idea."),
                    new Line("pout", "¡La piedra pesa mucho! ¿Me ayudas?", "Stone is so heavy! Help me?"),
                    new Line("think", "¿Hacemos un puente de piedra?", "Shall we build a stone bridge?"),
                    new Line("wink", "Yo pongo la primera piedra.", "I'll lay the first stone."));
            case "torch" -> pick(n,
                    new Line("relief", "¡Una antorcha! Ya veo mis pies.", "A torch! Now I can see my feet."),
                    new Line("wink", "Con una antorcha veo el camino.", "With a torch I can see the way."),
                    new Line("doubt", "¿Una antorcha para leer?", "A torch for reading?"),
                    new Line("panic", "¡Una sombra! Ah, es la antorcha.", "A shadow! Oh, it's the torch."),
                    new Line("proud", "¡Una antorcha para la noche!", "A torch for the night!"));
            case "bread" -> n==0
                    ? new Line(playful ? "pout" : "wink", "¿Y mi pan? ¡Tengo hambre!", "Where's my bread? I'm hungry!")
                    : pick(n-1,
                            new Line("doubt", "¿Pan con aceite o con tomate?", "Bread with oil or tomato?"),
                            new Line("sad", "Ay… ¡yo quería un poco de pan!", "Oh… I wanted some bread!"),
                            new Line("wink", "Con ese pan, ¡un bocadillo!", "With that bread, a sandwich!"),
                            new Line("proud", "Yo llevo el pan. Tú, el queso.", "I'll bring bread. You bring cheese."));
            case "chest" -> pick(n,
                    new Line("doubt", "¿Cabe mi cama en el cofre?", "Will my bed fit in the chest?"),
                    new Line("wink", "¿Un cofre dentro de otro cofre?", "A chest inside another chest?"),
                    new Line("pout", "¿Hay sitio en el cofre para mí?", "Is there room in the chest for me?"),
                    new Line("think", "¿Qué guardamos en el cofre?", "What shall we keep in the chest?"),
                    new Line("proud", "Un cofre para mis tesoros.", "A chest for my treasures."));
            default -> null;
        };
    }

    /** Follow-up lines refer to what happened, never to a guessed inventory or location. */
    private static Line callback(String id, int n, boolean playful, boolean advanced) {
        return switch(id) {
            case "mine_copper", "mine_diamond", "mine_emerald", "mine_gold", "mine_lapis",
                    "mine_quartz", "mine_debris", "mine_deepslate" -> pick(n,
                    new Line("wow", "¡Otro hallazgo! ¿Me lo enseñas?", "Another find! Will you show me?"),
                    new Line("side_eye", "¿Y si hay más debajo?", "What if there's more underneath?"),
                    new Line("tease", "¡Ja, ja! ¡Yo también quiero buscar!", "Ha ha! I want to search too!"));
            case "mine_redstone" -> pick(n,
                    new Line("doubt", "Una luz, dos cables y tres errores.", "One light, two wires and three bugs."),
                    new Line("facepalm", "¡Ay! ¿Y si programo un interruptor?", "Oh! What if I code a switch?"),
                    new Line("laugh", "¡Ja, ja! Con luz veo mejor el código.", "Ha ha! With light I can read the code better."));
            case "mine_snow", "mine_ice" -> pick(n,
                    new Line("sad", "Tengo frío… ¿Me prestas un abrigo?", "I'm cold… Can I borrow a coat?"),
                    new Line("tease", "¡Ja, ja! ¡Esto no es Cádiz!", "Ha ha! This isn't Cádiz!"),
                    new Line("relief", "Para el frío, chocolate caliente.", "Hot chocolate for the cold."));
            case "place_planks" -> new Line("proud", "¡Madera! Yo hago el suelo.", "Wood! I'll do the floor.");
            case "place_stairs", "climb" -> pick(n,
                    new Line("relief", "Subo despacio. ¡No tengo prisa!", "I climb slowly. I'm in no hurry!"),
                    new Line("panic", "Subir, sí. ¿Y bajar?", "Going up, yes. What about down?"),
                    new Line("wink", "¿Subimos juntos?", "Shall we go up together?"));
            case "place_melon_seeds", "place_pumpkin_seeds", "place_cocoa", "place_flower",
                    "pot_flower", "place_beetroot" -> pick(n,
                    new Line("sleep", "¿Ya ha crecido? ¿Y ahora?", "Has it grown yet? How about now?"),
                    new Line("wink", "Tú plantas. Yo traigo agua.", "You plant. I'll bring water."),
                    new Line("think", "¿Qué plantamos después?", "What shall we plant next?"));
            case "mine_pumpkin" -> new Line("shock", "¡Una calabaza! ¿Me la pongo?", "A pumpkin! Shall I wear it?");
            case "eat_cake", "use_cookie", "use_pie", "use_honey" -> pick(n,
                    new Line("sad", "Ay… ¿y mi postre?", "Oh… what about my dessert?"),
                    new Line("wink", "¿Compartimos algo dulce?", "Shall we share something sweet?"),
                    new Line("pout", "¡Yo también quiero probarlo!", "I want to try it too!"));
            case "use_spyglass", "use_eye", "glide" -> pick(n,
                    new Line("wow", "¡Qué lejos! ¿Vamos juntos?", "So far away! Shall we go together?"),
                    new Line("think", "¿Qué se ve desde arriba?", "What can you see from above?"),
                    new Line("wink", "¿Ves Cádiz desde ahí?", "Can you see Cádiz from there?"));
            case "kill_zombie", "kill_skeleton", "kill_creeper", "kill_spider", "kill_enderman",
                    "kill_witch", "kill_ghast", "kill_blaze", "kill_phantom", "kill_pillager" -> pick(n,
                    new Line("relief", "¡Menos mal! Ya respiro.", "What a relief! I can breathe again."),
                    new Line("angry", "¡A mi amigo se le respeta!", "Show my friend some respect!"),
                    new Line("panic", "¡Qué susto! ¿Estás bien?", "What a fright! Are you okay?"),
                    new Line("proud", "¡Buen trabajo! Yo vigilo.", "Well done! I'll keep watch."));
            case "sleep" -> pick(n,
                    new Line("sleep", "No estoy dormido. Estoy… pensando.", "I'm not asleep. I'm… thinking."),
                    new Line("wink", "¿Soñamos en español?", "Shall we dream in Spanish?"),
                    new Line("pout", "¿Quién ha puesto la alarma?", "Who set the alarm?"));
            case "record", "bell" -> pick(n,
                    new Line("shock", "¡Eso se oye hasta en Tromsø!", "You can hear that all the way in Tromsø!"),
                    new Line("wink", "¿Otra vez? ¡Me gusta el ritmo!", "Again? I like the rhythm!"),
                    new Line("doubt", "¿Tú oyes lo mismo que yo?", "Do you hear what I hear?"));
            case "villager_talk", "villager_trade" -> pick(n,
                    new Line("think", "¿Qué tal si hablamos con él?", "How about we talk to him?"),
                    new Line("wink", "¿Me presentas al vecino?", "Will you introduce me to the neighbour?"),
                    advanced ? new Line("doubt", "¿Se le da bien regatear?", "Is he good at haggling?")
                             : new Line("pout", "¿Puedo hablar yo?", "Can I speak?"));
            case "boat", "swim" -> pick(n,
                    new Line("relief", "¡Agua! Esto me recuerda a Cádiz.", "Water! This reminds me of Cádiz."),
                    new Line("wow", "¿Vamos hasta la otra orilla?", "Shall we go to the other bank?"),
                    playful ? new Line("panic", "¿Quién lleva la toalla?", "Who's got the towel?")
                            : new Line("wink", "¡Vamos al agua!", "Let's get in the water!"));
            default -> null;
        };
    }

    /** A variation replaces one eligible line. Revisit the plain lesson between jokes. */
    static Line action(String id, int priorCount, boolean jokes, String style, String level) {
        if (!jokes || style.equals("calm")) return null;
        boolean playful = style.equals("playful");
        boolean advanced = level.equals("challenge");
        int interval = playful ? 2 : 3;
        if (priorCount > 0 && priorCount % interval != 1) return null;
        int n = priorCount / interval;
        if (priorCount > 0) {
            var familiar = familiar(id,n,playful);
            if (familiar!=null) return familiar;
            var callback = callback(id,n,playful,advanced);
            if (callback!=null) return callback;
        }
        // Friendly saves the larger reactions for memorable events. Playful
        // can also riff on the everyday ones, without a second notification.
        return switch (id) {
            case "mine_coal" -> new Line("proud", "¡Carbón! Ya podemos cocinar.", "Coal! Now we can cook.");
            case "mine_iron" -> new Line("think", "¡Hierro! ¿Dónde pongo el horno?", "Iron! Where should I put the furnace?");
            case "mine_emerald" -> new Line("side_eye", "¿Cambiarías una esmeralda por mi bigote?",
                    "Would you trade an emerald for my moustache?");
            case "mine_gold" -> new Line("shock", "¡Una mina de oro! ¿Me pellizcas?", "A gold mine! Pinch me?");
            case "mine_lapis" -> new Line("wow", "¿Ves ese azul? ¡Como el mar!", "See that blue? Like the sea!");
            case "mine_debris" -> new Line("relief", "¡Al fin! ¿Hace cuánto lo buscabas?", "At last! How long were you looking for it?");
            case "mine_dirt" -> playful ? new Line("sad", "Ay… ¡tierra en los zapatos!", "Oh… dirt in my shoes!") : null;
            case "mine_sand" -> new Line("wink", "Con arena hacemos una ventana.", "We can make a window with sand.");
            case "mine_gravel" -> new Line("think", "¿Y si cavamos un poco más?", "What if we dig a little more?");
            case "mine_clay" -> new Line("doubt", "¿Se cuece la arcilla como el pan?", "Do you bake clay like bread?");
            case "mine_quartz" -> new Line("wow", "¿Construimos un palacio de cuarzo?", "Shall we build a quartz palace?");
            case "mine_netherrack" -> new Line("panic", "¡Fuego eterno! Mi camisa, por favor…", "Eternal fire! Mind my shirt…");
            case "mine_melon" -> new Line("wink", "¿Corto la sandía? ¡Mitad y mitad!", "Shall I cut the melon? Half each!");
            case "mine_bamboo" -> new Line("proud", "Con bambú hago un palo.", "I can make a stick from bamboo.");
            case "mine_sugar_cane" -> new Line("wink", "¡Papel para escribir a Cádiz!", "Paper to write home to Cádiz!");
            case "mine_web" -> new Line("doubt", "¿Hilo para coser mi camisa?", "String to sew my shirt?");
            case "mine_spawner" -> new Line("relief", "¡Un peligro menos!", "One less danger!");
            case "mine_diamond" -> new Line("shock", "¡Diamantes! ¿Me haces un anillo?", "Diamonds! Will you make me a ring?");
            case "mine_ice", "mine_snow" -> new Line("wink", "¡Qué frío! Como en Tromsø.", "So cold! Just like Tromsø.");
            case "mine_cactus" -> new Line("side_eye", "Un cactus. Mejor sin abrazos.", "A cactus. Better skip the hugs.");
            case "mine_redstone" -> playful
                    ? new Line("facepalm", "Yo programo la luz. ¿Cómo se apaga?",
                               "I'll program the light. How do I turn it off?") : null;
            case "mine_obsidian" -> new Line("sleep", "Toca esperar. ¿Una siesta?", "Time to wait. A nap?");
            case "place_campfire" -> new Line("relief", "¡Fuego! Ya no tengo frío.", "Fire! I'm warm now.");
            case "place_cobble" -> new Line("proud", "¡Piedra! Que dure muchos años.", "Stone! May it last for years.");
            case "place_bricks" -> new Line("wink", "¿La casa tendrá terraza?", "Will the house have a terrace?");
            case "place_glass" -> new Line("wow", "¡Una ventana! ¿Qué se ve?", "A window! What's the view?");
            case "place_fence" -> new Line("doubt", "¿Dentro o fuera? Yo, dentro.", "Inside or outside? I'm staying in.");
            case "place_chest" -> new Line("think", "¿Qué meto en el cofre?", "What shall I put in the chest?");
            case "place_furnace" -> new Line("wink", "¡Un horno! ¿Quién cocina?", "A furnace! Who's cooking?");
            case "place_lantern" -> new Line("relief", "¡Luz! Ya no tengo miedo.", "Light! I'm not afraid anymore.");
            case "place_bookshelf" -> new Line("proud", "¿Construimos una biblioteca?", "Shall we build a library?");
            case "place_rail" -> new Line("wow", "¿Adónde va el tren?", "Where's the train going?");
            case "place_scaffold" -> new Line("panic", "¡Desde arriba todo parece pequeño!", "Everything looks tiny from up there!");
            case "place_sapling" -> new Line("think", "Un árbol pequeño. ¿Y mañana?", "A little tree. What about tomorrow?");
            case "place_wheat" -> new Line("wink", "Hoy trigo, mañana pan.", "Wheat today, bread tomorrow.");
            case "use_milk" -> new Line("tease", "¡Ja, ja! ¡Un bigote de leche!", "Ha ha! A milk moustache!");
            case "use_golden_apple" -> new Line("shock", "¿Una manzana de oro? ¡Qué lujo!", "A golden apple? How fancy!");
            case "use_baked_potato" -> new Line("panic", "¡Cuidado! La patata quema.", "Careful! The potato's hot.");
            case "use_stew" -> new Line("wink", "¡Sopa! Yo traigo las cucharas.", "Soup! I'll bring the spoons.");
            case "use_bottle" -> new Line("think", "¿Qué hay en la botella?", "What's in the bottle?");
            case "use_egg" -> new Line("doubt", "¿Un huevo volador?", "A flying egg?");
            case "use_lava" -> new Line("panic", "¡Qué calor! ¡Y sin playa!", "So hot! And no beach!");
            case "use_rocket" -> new Line("wow", "¿Se verá desde Cádiz?", "Will they see it from Cádiz?");
            case "pick_apple" -> new Line("wink", "Una manzana. ¿La compartimos?", "An apple. Shall we share it?");
            case "pick_egg" -> new Line("proud", "¡Un huevo para la tortilla!", "An egg for the omelette!");
            case "pick_bone" -> new Line("think", "¿A quién le damos el hueso?", "Who shall we give the bone to?");
            case "pick_paper" -> new Line("wink", "¡Papel! ¿Escribimos una postal?", "Paper! Shall we write a postcard?");
            case "pick_stick" -> new Line("tease", "¡Ja, ja! ¡Un palo mágico!", "Ha ha! A magic stick!");
            case "pick_iron" -> new Line("wow", "¡Un lingote de hierro! ¡Qué peso!", "An iron ingot! So heavy!");
            case "pick_gunpowder" -> new Line("panic", "¡Peligro! Lejos del fuego.", "Danger! Keep it away from fire.");
            case "pick_string" -> new Line("think", "¿Un hilo para mi cometa?", "String for my kite?");
            case "fish_caught" -> advanced
                    ? new Line("wink", "¿Hacemos pescaíto frito, como en Cádiz?", "Shall we fry some fish, Cádiz style?")
                    : new Line("wink", "¿Cocino yo?", "Shall I cook?");
            case "kill_skeleton" -> new Line("angry", "¡Ya basta de flechas!", "Enough with the arrows!");
            case "kill_zombie" -> new Line("angry", "¡Deja mi puerta en paz!", "Leave my door alone!");
            case "kill_creeper" -> new Line("panic", "¿Has oído eso? ¡Mi corazón!", "Did you hear that? My heart!");
            case "kill_spider" -> new Line("relief", "¿Y el hilo? ¡Yo no miro!", "Where's the string? I'm not looking!");
            case "kill_ghast" -> new Line("sad", "¿Has oído ese llanto?", "Did you hear that crying?");
            case "kill_phantom" -> new Line("sleep", "Propongo dormir. ¿Quién vota a favor?", "I suggest sleeping. All in favour?");
            case "kill_blaze" -> new Line("angry", "¡Ya está bien de tanto fuego!", "Enough of all that fire!");
            case "kill_dragon" -> new Line("wow", "¡El dragón! ¿Quién se lo cuenta a mi madre?",
                                         "The dragon! Who's telling my mum?");
            case "sleep" -> new Line("sleep", "Buenas noches. Cinco minutos más…", "Good night. Five more minutes…");
            case "swim" -> new Line("wink", "¡A nadar! Como en Cádiz.", "Let's swim! Just like Cádiz.");
            case "use_spyglass" -> new Line("wink", "¿Qué hay ahí lejos? ¡Vamos a explorar juntos!",
                                            "What's over there? Let's explore together!");
            case "villager_trade" -> new Line("side_eye", "¿Buen trato? A ver ese precio…", "Good deal? Let's see that price…");
            case "record" -> new Line("laugh", "¡Música! Yo bailo fatal.", "Music! I'm a terrible dancer.");
            case "brew" -> new Line("side_eye", "¿Quién se atreve a beber eso?", "Who dares drink that?");
            case "open_ender" -> new Line("wow", "¡Un cofre mágico! ¿Cómo funciona?", "A magic chest! How does it work?");
            case "open_barrel" -> new Line("doubt", "¿Abrimos otro barril?", "Shall we open another barrel?");
            case "open_furnace" -> new Line("wink", "¡El horno! ¿Ya está la cena?", "The furnace! Is dinner ready?");
            case "open_smoker" -> new Line("proud", "¿Cocino yo o cocinas tú?", "Shall I cook or will you?");
            case "open_cartography" -> new Line("facepalm", "¿Dónde estamos? Me he perdido.", "Where are we? I'm lost.");
            case "open_anvil" -> new Line("think", "¿Se puede reparar mi brújula?", "Can my compass be repaired?");
            case "shield_block" -> new Line("relief", "¡Bendito escudo!", "Thank goodness for that shield!");
            case "raid_win" -> new Line("wow", "¡El pueblo está de fiesta!", "The village is celebrating!");
            case "target" -> new Line("shock", "¡Lo he visto! ¡Diana!", "I saw it! Bullseye!");
            case "horse" -> new Line("proud", "¡A caballo! ¿Vamos a la playa?", "On horseback! Shall we go to the beach?");
            case "minecart" -> new Line("panic", "¡Vamos muy rápido! ¿Hay frenos?", "We're going so fast! Are there brakes?");
            case "pig" -> new Line("laugh", "¡Ja, ja! ¡Ese cerdo lleva pasajeros!", "Ha ha! That pig carries passengers!");
            case "strider" -> new Line("doubt", "¿De verdad cruzamos por aquí?", "Are we really crossing here?");
            case "glide" -> new Line("shock", "¡Qué lejos! ¿Eso es Cádiz?", "So far away! Is that Cádiz?");
            case "use_cookie" -> playful
                    ? new Line("sad", "Ay… ¿y mi galleta?", "Oh… what about my biscuit?")
                    : new Line("sad", "¿Y mi galleta?", "What about my biscuit?");
            case "use_map" -> playful
                    ? new Line("doubt", "¿Tengo el mapa al revés?", "Is my map upside down?") : null;
            case "place_door" -> playful
                    ? new Line("tease", "¡Una puerta! ¿Puedo entrar?", "A door! Can I come in?") : null;
            case "place_ladder" -> playful
                    ? new Line("panic", "Una escalera… Tú primero.", "A ladder… You first.") : null;
            case "use_potion" -> playful
                    ? new Line("doubt", "¿Eso se puede beber?", "Can you drink that?") : null;
            case "bell" -> playful
                    ? new Line("shock", "¡La campana! ¿Ya es la hora de comer?", "The bell! Is it lunchtime already?") : null;
            case "boat" -> playful
                    ? new Line("proud", "¡En barco! Yo soy el capitán.", "By boat! I'm the captain.") : null;
            case "villager_talk" -> playful
                    ? new Line("pout", "¿Y yo? ¡También quiero hablar!", "What about me? I want to talk too!") : null;
            default -> null;
        };
    }

    /** Hold each portrait long enough to read. Replays use the same gesture. */
    static String frame(String mood, double t, boolean jokes, String style) {
        return frame(mood,t,jokes,style,0);
    }

    static String frame(String mood, double t, boolean jokes, String style, int variation) {
        boolean calm = style.equals("calm");
        boolean banter = jokes && !calm;
        boolean playful = banter && style.equals("playful");
        int take = (variation * 0x9e3779b9) >>> 30;
        double beat = .48 + take*.065;
        if (mood.equals("typing")) return calm || t%(6.4+beat) < 5.9 ? "listen" : "think";
        if (mood.equals("waiting")) return calm || t%(4+beat) < 3.2 ? "think" : "listen";
        if (calm && t > 1.8) return "listen";
        return switch (mood) {
            case "ready" -> t < beat ? "ready" : t < 1.5 ? "talk" : "listen";
            case "listen" -> t < 1.1 ? "talk" : t < 1.1+beat ? "think" : "listen";
            case "hint" -> t < beat ? "think" : t < 2.1 ? "hint" : t < 3 ? "talk" : "listen";
            case "explain" -> t < beat ? "think" : t < 2.2 ? "explain" : t < 3.1 ? "talk" : "listen";
            case "yes", "cheer" -> {
                if (t < beat && take==1) yield "wow";
                if (t < 2.2) yield mood;
                if (t < 2.2+beat && banter && take==2) yield "wink";
                if (t < 2.2+beat && take==3) yield "yes";
                yield t < 4.6 ? "proud" : "listen";
            }
            case "proud", "wow" -> t < 1.3 ? mood : t < 1.5+beat ? "yes" : t < 4.3 ? "proud" : "listen";
            case "shock", "panic" -> {
                if(t < beat && take==2) yield "doubt";
                if(t < 2.4) yield mood;
                if(t < 2.4+beat) yield take==1 ? "confused" : "talk";
                yield t < 4.6 ? "relief" : "listen";
            }
            case "relief" -> t < beat ? "talk" : t < 3.2 ? "relief" : "ready";
            case "tease", "laugh" -> !banter ? "ready" : t < .3 ? (take==1 ? "side_eye" : "tease")
                    : t < 3.6 ? "laugh" : t < 4.3 ? (playful && take==2 ? "pout" : "wink") : "listen";
            case "sad" -> !banter ? "ready" : t < 3.6 ? "sorry" : t < 4.4 ? "pout" : "listen";
            case "angry" -> !banter ? "ready" : t < 3.2 ? "annoyed" : t < 4.3 ? "relief" : "listen";
            case "pout","facepalm" -> !banter ? "ready" : t < 2.4 ? mood : t < 2.4+beat ? "tease" :
                    t < 4 ? (playful && take!=1 ? "laugh" : "wink") : "listen";
            case "doubt","side_eye","confused" -> !banter ? "ready" : t < 1.7 ? mood :
                    t < 2.7 ? (take==1 ? "think" : "doubt") : t < 3.5 ? "talk" : "listen";
            case "sleep" -> t < .6 ? "talk" : t < 3.6 ? "sleep" : t < 3.6+beat ? "relief" : "ready";
            case "wink" -> t < .45 ? "talk" : t < 2 && banter ? "wink" : t < 2.2+beat ? "talk" : "listen";
            case "talk" -> t < beat ? "ready" : t < 2 ? "talk" : t < 3 && take==2 ? "explain" : "listen";
            case "think","sorry" -> t < 2.2 ? mood : "listen";
            default -> "ready";
        };
    }

    static String tone(String pose){
        return switch(pose){
            case "tease","laugh" -> "laugh";
            case "sad","pout" -> "sad";
            case "angry" -> "angry";
            case "panic","shock" -> "startled";
            case "wow","cheer","yes","proud","celebrate" -> "happy";
            case "sleep" -> "sleepy";
            case "doubt","side_eye","confused" -> "skeptical";
            case "relief" -> "relief";
            case "wink" -> "playful";
            case "facepalm","annoyed" -> "exasperated";
            default -> "neutral";
        };
    }

    /** Vertical gesture in portrait heights. Calm leaves the image still. */
    static double lift(String mood, double t, String style) {
        return lift(mood,t,style,0);
    }

    static double lift(String mood, double t, String style, int variation) {
        if (style.equals("calm")) return 0;
        int take = (variation * 0x9e3779b9) >>> 30;
        double beat = .48 + take*.065;
        double entrance = pulse(t,0,beat);
        double breath = .008*Math.sin(t*(2.4+take*.15));
        double energy = style.equals("playful") ? 1.0 : .8;
        return breath + energy * switch (mood) {
            case "cheer", "wow" -> .085*entrance + .045*pulse(t,beat,.42);
            case "shock","panic" -> .08*pulse(t,0,.32) + .035*pulse(t,.32,beat) - .02*pulse(t,2.6,.8);
            case "yes", "proud" -> .035*entrance - .026*pulse(t,beat,.33) + .022*pulse(t,beat+.33,.4);
            case "wink" -> .03*entrance + .022*pulse(t,.75,.5);
            case "laugh", "tease" -> .045*pulse(t,.25,3.35)*Math.abs(Math.sin(t*(7+take*.6)));
            case "pout","facepalm" -> -.025*pulse(t,0,2.2) + .045*pulse(t,2.4,.45);
            case "sad" -> -.032*pulse(t,0,3.6);
            case "angry" -> .052*entrance + .023*pulse(t,.68,.45) + .02*pulse(t,1.25,.36);
            case "sleep" -> -.022*pulse(t,.4,3.2) + .028*pulse(t,3.6,.65);
            case "typing", "waiting" -> 0;
            default -> .025*entrance;
        };
    }

    private static double pulse(double t, double start, double length) {
        double phase=(t-start)/length;
        return phase>0 && phase<1 ? Math.sin(Math.PI*phase) : 0;
    }
}
