from typing import Any

from app.services.ai.provider import (
    AIProvider,
    ContentGenerationRequest,
    GeneratedContentDraft,
)

# Three distinct original calm story templates per category so consecutive
# "Another story" requests always deliver fresh narratives even without an LLM key.
_CATEGORY_VARIANTS: dict[str, list[tuple[str, str, str, str]]] = {
    "science_and_technology": [
        (
            "The Quiet Mechanics of Light",
            "Across quiet observatories and glass laboratories, small measurements unfold slowly.",
            "Every photon travels patiently from distant lenses to calm recording instruments.",
            "The instruments keep a steady hum as the evening laboratory dims into rest.",
        ),
        (
            "Clockwork Under the Stars",
            "In a high alpine station, brass pendulums swing with unhurried precision beneath clear skies.",
            "Gear teeth meet without friction, counting quiet seconds across a sleeping valley.",
            "Time softens into a steady rhythm, carrying no urgency toward dawn.",
        ),
        (
            "Signals Across the Quiet Ocean",
            "Far below the surface waves, slender glass cables carry faint pulses of soft light.",
            "While continents rest on either side, tiny relays pass each whisper patiently through the deep.",
            "All that remains above is dark water rocking slowly under pale moonlight.",
        ),
    ],
    "history": [
        (
            "Lanterns of the Ancient Harbor",
            "Along stone quays where wooden merchant vessels once rested, evening settled without hurry.",
            "Archivists closed their cedar ledgers by warm oil lamps as the tide softened against the walls.",
            "By midnight, only the gentle creak of mooring ropes answered the quiet sea.",
        ),
        (
            "The Courtyard Mapmakers",
            "Beneath arched stone corridors, travelers dried parchment charts from distant coastal towns.",
            "Ink blended with rainwater into calm coastlines and gentle compass roses drawn by candlelight.",
            "The maps were rolled carefully inside wooden tubes to rest until sunrise.",
        ),
        (
            "Evening Tea on the Silk Road",
            "Inside a walled desert caravanserai, cool clay floors held the stillness left behind by dusk.",
            "Caravan bells fell quiet beside the fountain while warm cardamom tea steamed softly in small bowls.",
            "Stars gathered overhead above the silent courtyard arches.",
        ),
    ],
    "mystery": [
        (
            "The Observatory Ledger",
            "In a hillside library above a sleeping valley, a bookmark waited inside an atlas of tides.",
            "Each gentle clue led not to alarm, but to an old astronomer's forgotten note about twilight.",
            "Closing the atlas felt like tucking away a calm secret for tomorrow.",
        ),
        (
            "The Postcard From Mist Harbor",
            "Inside a brass desk drawer lay an unstamped postcard stamped only with a lighthouse sketch.",
            "A librarian traced the faint ink lines to a quiet cove painted a hundred autumns ago.",
            "Nothing needed solving tonight; the mystery rested peacefully beside the lamp.",
        ),
        (
            "Footprints by the Glass Conservatory",
            "After a soft evening rain, tiny bird tracks crossed the flagstones outside the warm greenhouse.",
            "Following them past potted ferns revealed a robin sheltering calmly beneath a cedar bench.",
            "The conservatory glass misted over as rain pattered quietly on the roof.",
        ),
    ],
    "space_and_astronomy": [
        (
            "Drift Between Quiet Constellations",
            "Far beyond the blue rim of Earth, rings of ice turn silently around amber giants.",
            "Starlight crosses vast calm distances, arriving as steady pinpoints in the midnight sky.",
            "Beneath that wide stillness, the horizon glows softly and invites deep rest.",
        ),
        (
            "Moons of Silver Frost",
            "Orbiting patiently in the outer dark, small icy moons trace slow circles of unbroken peace.",
            "Pale reflections ripple across ancient craters untouched by wind or hurried hours.",
            "Everything moves gently on orbits measured in quiet seasons.",
        ),
        (
            "The Telescope Dome at Midnight",
            "On a dry desert mesa, a white dome opens silently to greet a river of faint dust and stars.",
            "No footsteps echo across the gravel; only the cool night breeze passes the observatory rail.",
            "The sky stays wide, familiar, and endlessly serene.",
        ),
    ],
    "psychology": [
        (
            "Rooms of Quiet Attention",
            "The mind works like a gentle courtyard after sunset, setting down the errands of the day.",
            "As thoughts pass like slow clouds, attention softens toward ease and unhurried breathing.",
            "You can leave every open door gently latched until the morning light arrives.",
        ),
        (
            "Folding Up the Day",
            "Like neatly stacked linen on a cedar shelf, finished tasks wait quietly without calling out.",
            "Noticing what can rest now frees space for warmth, ease, and steady quiet.",
            "Nothing asks to be solved in the stillness of this hour.",
        ),
        (
            "Listening to the Pause Between Words",
            "Calm conversations have wide margins where silence holds half the comfort.",
            "Breathing out a little slower mirrors that quiet pause, softening tension from jaw to shoulders.",
            "Rest follows easily when effort steps aside.",
        ),
    ],
    "philosophy": [
        (
            "Evening by the Stone Garden",
            "Thinkers who walked beneath cypress trees learned that silence holds as much wisdom as speech.",
            "Nothing urgent remains to solve tonight; simple stillness is enough.",
            "Raked gravel curves around mossy stones beneath the patient dusk.",
        ),
        (
            "The Lantern on the Riverbank",
            "A single warm lantern reveals just enough of the path without asking to see the whole valley.",
            "Contentment grows when tonight is allowed to be simple, small, and unhurried.",
            "The river carries pale reflections smoothly past the reeds.",
        ),
        (
            "Notes From a Quiet Porch",
            "Watching clouds rearrange themselves reminds us that striving gently gives way to acceptance.",
            "Each moment settles into place on its own schedule without needing constant direction.",
            "Evening air cools softly across the wooden steps.",
        ),
    ],
    "mythology": [
        (
            "The Ferryman of Silver Clouds",
            "Old legends spoke of a gentle river crossing the dusk sky, carried by lanterns of pale mist.",
            "Travelers rested beneath embroidered constellations until morning gathered softly beyond the ridge.",
            "The wooden oar moved without a sound through starlit cloud.",
        ),
        (
            "The Weaver of Twilight Looms",
            "High above misty pines, storytellers imagined quiet looms spinning indigo threads from fading light.",
            "Each calm thread tucked another hillside gently beneath the blanket of night.",
            "Even the mountain streams hushed to listen.",
        ),
        (
            "The Owl Who Kept the Moon Key",
            "In ancient woodland tales, a snowy owl carried the silver key that dimmed the forest canopy.",
            "Wingbeats made no sound as branches cradled resting birds and mossy hollows grew warm.",
            "Soft moonlight pooled quietly on fallen leaves.",
        ),
    ],
    "fiction_and_storytelling": [
        (
            "The Bookshop at Midnight Tide",
            "A narrow wooden bookshop smelled of rain, cedar paper, and cooling chamomile tea.",
            "Raindrops traced slow lines down the bay window while the brass clock ticked unhurriedly.",
            "The reading lamp clicked softly down to amber as the harbor fell asleep.",
        ),
        (
            "The Sleeper Train Through Pine Country",
            "Warm curtains swayed beside a frosted window as distant village lights drifted softly behind.",
            "The rhythmic hush of rails over timber bridges carried travelers gently through misty valleys.",
            "Wool blankets stayed warm while pine silhouettes glided past.",
        ),
        (
            "The Bakery Before Dawn",
            "Inside a quiet stone lane, warm ovens waited softly while flour rested in wooden bowls.",
            "The baker listened to steady wind along the shutters, moving with calm familiar grace.",
            "Outside, cobblestones glistened gently beneath a soft lamp.",
        ),
    ],
    "general_knowledge": [
        (
            "Small Wonders of the Evening World",
            "Across the globe, owls glide without sound while tides answer the steady pull of the moon.",
            "Even the quietest corners of ordinary life carry patient, fascinating craft.",
            "Nature keeps its slow evening rhythms effortlessly through the dark.",
        ),
        (
            "How Clouds Hold the Sky",
            "Millions of tiny droplets float lazily on rising evening air, shaping castles of mist.",
            "As warmth leaves the meadows, high ribbons drift softly toward pale horizons.",
            "The atmosphere settles into cool equilibrium overnight.",
        ),
        (
            "The Quiet Art of Paper Making",
            "In mountain valleys, artisans once dipped linen screens slowly into cool clear spring water.",
            "Thin sheets dried flat between wool felts, keeping the scent of cedar and calm patience.",
            "Simple crafts remind us how restorative unhurried work can be.",
        ),
    ],
    "nature_and_wildlife": [
        (
            "Cedar Mist After Dusk",
            "Tall evergreens hold the cool scent of evening dew as forest trails grow hushed.",
            "A distant stream smooths river stones beneath a canopy of slow-moving leaves.",
            "Night settles softly over moss, fern, and sleeping pines.",
        ),
        (
            "Tide Pools Under Moonlight",
            "Along a sheltered rocky shore, calm pools reflect constellations like tiny dark mirrors.",
            "Cool sea air brushes past smooth pebbles as distant waves unroll gently and recede.",
            "The coastline breathes in slow, steady swells.",
        ),
        (
            "Fireflies Over the Clover Meadow",
            "Warm summer grass releases its sweet hay scent while soft lanterns drift between low reeds.",
            "No hurry lives in the meadow; light rises, fades, and rests in gentle intervals.",
            "A quiet breeze rocks the clover until midnight.",
        ),
    ],
    "educational_podcasts": [
        (
            "Notes From a Quiet Field Guide",
            "Take an unhurried walk through the craft of maps, compasses, and celestial navigation.",
            "Simple instruments and patient curiosity carried travelers gently beneath familiar stars.",
            "Good questions can rest gently overnight and greet morning refreshed.",
        ),
        (
            "How Bridges Listen to the Wind",
            "Engineers design long spans to bend slightly with evening breezes, turning force into calm sway.",
            "Every cable and stone arch shares weight cooperatively across still dark water.",
            "Quiet balance keeps the crossing steady through the night.",
        ),
        (
            "The Secret Life of Old Libraries",
            "Thick plaster walls hold steady humidity and soft acoustics built for unhurried reading.",
            "Rows of clothbound volumes absorb stray echoes, turning footsteps into gentle whispers.",
            "Knowledge rests patiently on cedar shelves until daylight.",
        ),
    ],
}


_HINDI_CATEGORY_VARIANTS: dict[str, list[tuple[str, str, str, str]]] = {
    "science_and_technology": [
        (
            "प्रकाश की शांत यात्रा",
            "रात की खामोश प्रयोगशालाओं में, रोशनी की नन्हीं किरणें बिना किसी जल्दबाज़ी के धीरे-धीरे सफ़र करती हैं।",
            "काँच के लेंसों से गुज़रती हर किरण एक मधुर लय में बहती है, जैसे समय भी अब आराम करना चाहता हो।",
            "उपकरणों की हल्की गुनगुनाहट के बीच पूरा कमरा गहरे और सुकून भरे सन्नाटे में डूब जाता है।",
        ),
        (
            "तारों के नीचे घड़ी की धीमी टिक-टिक",
            "ऊँचे पहाड़ों पर बनी एक शांत वेधशाला में, पीतल का पेंडुलम बहुत धीमे और नरम ढंग से झूलता रहता है।",
            "हर सेकंड बिना किसी शोर के गुज़रता है, जैसे सोती हुई वादी के ऊपर एक मुलायम चादर फैल रही हो।",
            "अब सुबह तक किसी काम की जल्दी नहीं... बस धीमी साँस और शांत रात है।",
        ),
        (
            "समुद्र की गहराई में रोशनी के संदेश",
            "नीले समंदर की गहरी शांत सतह के नीचे, काँच की पतली तारें धीमे-धीमे हल्की रोशनी आगे बढ़ाती हैं।",
            "ऊपर दुनिया सो रही होती है, और नीचे लहरें सिर्फ़ एक कोमल झूले की तरह हिलती रहती हैं।",
            "चाँदनी की हल्की चमक पानी पर तैरते हुए सबको आराम का संकेत देती है।",
        ),
    ],
    "history": [
        (
            "पुराने बंदरगाह के टिमटिमाते दीपक",
            "पत्थर के पुराने घाटों पर, जहाँ कभी लकड़ी की नावें आकर ठहरती थीं, शाम बहुत धीरे से उतरती थी।",
            "तेल के गुनगुने दीयों की रोशनी में पन्ने बंद किए जाते थे, और समुद्र की लहरें किनारे से धीमे-धीमे बातें करती थीं।",
            "आधी रात होते-होते सिर्फ़ हवा की सरसराहट और शांत पानी का संगीत बाकी रह जाता था।",
        ),
        (
            "आँगन में नक्शा बनाने वाले मुसाफ़िर",
            "मेहराबदार पत्थर की ठंडी छाँव में, पुराने यात्री अपने कागज़ के नक्शे धीरे से सुखाते थे।",
            "दीपक की पीली आभा में बनी लहरदार रेखाएँ और छोटे-छोटे तारे किसी लोरी जैसे शांत लगते थे।",
            "रात होते ही सारे नक्शे लकड़ी के डिब्बों में सहेजकर रख दिए जाते, ताकि सुबह तक सब विश्राम कर सकें।",
        ),
        (
            "रेशम मार्ग की शांत शाम",
            "ऊँची दीवारों वाली पुरानी सराय में, ठंडी मिट्टी का फ़र्श दिन की थकान को धीरे-धीरे सोख लेता था।",
            "आँगन के फव्वारे के पास इलायची वाली गरम चाय की भाप ऊपर उठती हुई अंधेरे में घुल जाती थी।",
            "ऊपर आसमान में तारे एक-एक कर खिलते थे, और हर मुसाफ़िर चैन से आँखें मूँद लेता था।",
        ),
    ],
    "mystery": [
        (
            "वेधशाला की पुरानी डायरी",
            "घाटी के ऊपर बनी शांत किताबों की कोठरी में, एक पुराना रिबन ज्वार-भाटे की किताब के बीच रखा था।",
            "हर हल्का सा संकेत किसी चिंता की ओर नहीं, बल्कि एक बूढ़े खगोलशास्त्री की सुंदर शाम की याद की ओर जाता था।",
            "किताब को धीरे से बंद कर देना, किसी मीठे राज़ को कल सुबह तक आराम देने जैसा लगता है।",
        ),
        (
            "धुंध भरे बंदरगाह से आया कार्ड",
            "लकड़ी की पुरानी दराज़ में एक छोटा सा कार्ड रखा था, जिस पर केवल एक शांत प्रकाश-स्तंभ का चित्र बना था।",
            "उसकी हल्की नीली रेखाएँ सौ साल पहले की एक कोमल समुद्री खाड़ी की याद दिलाती थीं।",
            "आज रात किसी पहेली को सुलझाने की ज़रूरत नहीं... हर रहस्य अब दीये के पास शांति से सो सकता है।",
        ),
        (
            "काँच के बाग़ में नन्हें कदम",
            "शाम की हल्की बारिश के बाद, गरम ग्रीनहाउस के बाहर गीले पत्थरों पर चिड़िया के नन्हें निशान दिखे।",
            "उन्हें देखते हुए अंदर झाँका, तो एक छोटी सी चिड़िया लकड़ी की बेंच के नीचे चैन से आराम कर रही थी।",
            "बाहर बारिश की बूँदें काँच पर धीरे-धीरे फिसलती रहीं, जैसे रात को सुलाने वाली हल्की धुन हो।",
        ),
    ],
    "space_and_astronomy": [
        (
            "शांत तारामंडलों के बीच तैरती रात",
            "धरती के नीले किनारे से बहुत दूर, बर्फ़ के चमकीले छल्ले चुपचाप बड़े ग्रहों के चारों ओर घूमते हैं।",
            "तारों की रोशनी लंबी शांत दूरियाँ तय करके, रात के आकाश में नन्हीं कोमल बिंदियों की तरह उतरती है।",
            "उस अनंत खामोशी के नीचे हर थकान पिघलती जाती है, और मन गहरी नींद की ओर बहने लगता है।",
        ),
        (
            "चाँदी की धुंध वाले चंद्रमा",
            "दूर अंतरिक्ष के शांत अंधेरे में, छोटे-छोटे बर्फीले चंद्रमा बिना किसी आवाज़ के धीमे चक्कर लगाते हैं।",
            "उनकी सतह पर हल्की चाँदनी ठहरी रहती है, जहाँ न कोई तेज़ हवा है, न कोई जल्दबाज़ी।",
            "सब कुछ बहुत धीमे, बहुत सुरक्षित और बहुत शांत लय में चलता रहता है।",
        ),
        (
            "आधी रात को खुला टेलीस्कोप गुंबद",
            "रेगिस्तान की शांत पहाड़ी पर, एक सफ़ेद गुंबद चुपचाप खुलकर तारों से भरी नदी का स्वागत करता है।",
            "आस-पास सिर्फ़ ठंडी हवा की हल्की छुअन है, जो मन के सारे शोर को दूर उड़ा ले जाती है।",
            "आसमान इतना विशाल और अपना सा लगता है कि आँखें खुद-ब-खुद भारी होने लगती हैं।",
        ),
    ],
    "psychology": [
        (
            "शांत विचारों का खुला आँगन",
            "हमारा मन भी ढलती शाम के एक शांत आँगन जैसा है, जहाँ दिन भर के बोझ धीरे-धीरे नीचे रख दिए जाते हैं।",
            "जैसे हल्के बादल बिना रुके आगे बढ़ जाते हैं, वैसे ही हर विचार को प्यार से जाने दीजिए।",
            "अब हर दरवाज़ा नरमी से बंद है... सुबह तक कुछ भी करने या सोचने की ज़रूरत नहीं।",
        ),
        (
            "दिन को प्यार से समेटना",
            "जैसे धुले हुए मुलायम कपड़ों को अलमारी में सहेज कर रखा जाता है, वैसे ही आज की हर बात को आराम करने दीजिए।",
            "जो पूरा हो गया वह शांत है, और जो बाकी है वह सुबह की धूप में आराम से इंतज़ार करेगा।",
            "इस खामोश पल में सिर्फ़ आपका हल्का, गहरा और आरामदायक श्वास मौजूद है।",
        ),
        (
            "शब्दों के बीच की मीठी खामोशी",
            "सबसे सुकून भरी बातों में भी शब्दों से ज़्यादा आराम उस बीच के शांत ठहराव में होता है।",
            "हर साँस बाहर छोड़ते समय कंधों, माथे और पलकों को और भी हल्का महसूस होने दीजिए।",
            "जब कोशिशें थम जाती हैं, तब नींद अपने आप धीरे-धीरे पास चली आती है।",
        ),
    ],
    "philosophy": [
        (
            "पत्थर के बगीचे में शांत संध्या",
            "पुराने पेड़ों के नीचे बैठकर सोचने वालों ने जाना था कि बोलने से ज़्यादा गहराई शांति में होती है।",
            "आज रात किसी बड़े सवाल का जवाब खोजने की ज़रूरत नहीं... केवल शांत बने रहना ही काफ़ी है।",
            "रेत की कोमल लकीरें और काई से ढँके पत्थर धुंधले संध्या-प्रकाश में विश्राम करते हैं।",
        ),
        (
            "नदी किनारे एक गुनगुना दिया",
            "एक छोटा सा दिया पूरा जंगल नहीं, सिर्फ़ हमारे ठीक आगे का एक मुलायम कदम रोशन करता है।",
            "जब मन आज की इस छोटी सी शांति को अपना लेता है, तो सारी बेचैनी धीरे-धीरे विदा हो जाती है।",
            "नदी का पानी चाँद की हल्की परछाईं लिए चुपचाप आगे बहता रहता है।",
        ),
        (
            "बरामदे की शांत शाम",
            "आसमान में बदलते बादलों को देखकर समझ आता है कि हर चीज़ अपने समय से चुपचाप ठीक जगह पर बैठ जाती है।",
            "कुछ भी थामे रखने की ज़रूरत नहीं... रात की ठंडी हवा धीरे से हर उलझन को सुलझा देती है।",
            "लकड़ी की सीढ़ियों पर शाम की शांति नरमी से ठहर जाती है।",
        ),
    ],
    "mythology": [
        (
            "चाँदी के बादलों का नाविक",
            "पुरानी लोककथाओं में कहा जाता था कि शाम के आसमान में एक शांत नाव धीरे-धीरे तैरती है।",
            "तारों की छतरी के नीचे थके यात्री उस कोमल लय में डूबकर गहरे आराम में खो जाते थे।",
            "चप्पू के पानी को छूने की आवाज़ इतनी धीमी थी कि पूरी धरती को नींद आ जाए।",
        ),
        (
            "संध्या के करघे की कहानी",
            "ऊँचे धुंधले पेड़ों के पार, कहानीकार एक शांत करघे की कल्पना करते थे जो रात की नीली चादर बुनता था।",
            "हर नरम धागा किसी पहाड़ी, किसी गाँव और किसी थके मन को प्यार से ढँक देता था।",
            "पहाड़ी झरनों की आवाज़ भी उस लोरी को सुनने के लिए बहुत धीमी पड़ जाती थी।",
        ),
        (
            "चाँद की चाबी वाला उल्लू",
            "जंगल की पुरानी कहानियों में एक सफ़ेद उल्लू हर रात पेड़ों पर शांत चाँदनी फैलाने की चाबी लाता था।",
            "उसके पंखों की उड़ान में कोई आवाज़ न थी... बस घोंसलों में गर्माहट और मीठी नींद उतर आती थी।",
            "गिरे हुए पत्तों पर चाँदी की हल्की रोशनी चुपचाप ठहर जाती थी।",
        ),
    ],
    "fiction_and_storytelling": [
        (
            "बारिश में किताबों की छोटी दुकान",
            "लकड़ी की एक पुरानी किताबों की दुकान में भीगी मिट्टी, पुराने कागज़ और गुनगुनी चाय की मीठी खुशबू थी।",
            "खिड़की के काँच पर बारिश की बूँदें धीरे-धीरे फिसलती रहीं और पीतल की घड़ी शांत लय में चलती रही।",
            "पढ़ने वाले लैंप की रोशनी हल्की सुनहरी होकर धीमी पड़ी, और पूरा शहर चैन से सो गया।",
        ),
        (
            "चीड़ के जंगलों से गुज़रती रात की गाड़ी",
            "हल्के परदे खिड़की के पास धीरे से हिलते रहे, जबकि दूर गाँव की पीली बत्तियाँ पीछे छूटती चली गईं।",
            "पटरी पर गाड़ी की धीमी, एक-समान आवाज़ किसी लोरी की तरह हर यात्री को सहला रही थी।",
            "गर्म कंबल की गर्माहट में धुंधले पेड़ चुपचाप गुज़रते रहे।",
        ),
        (
            "भोर से पहले की शांत बेकरी",
            "एक खामोश पत्थर की गली में, गुनगुनी भट्ठी के पास आटा लकड़ी के बर्तनों में शांति से आराम कर रहा था।",
            "बाहर ठंडी हवा खिड़कियों से हल्के से छूकर गुज़र रही थी और अंदर सब कुछ सरल और सुरक्षित था।",
            "एक धीमे पीले लैंप के नीचे भीगी हुई सड़कें शांत चमक बिखेर रही थीं।",
        ),
    ],
    "general_knowledge": [
        (
            "शाम की दुनिया के छोटे अजूबे",
            "जब सूरज ढलता है, तो उल्लू बिना कोई आवाज़ किए हवा में तैरते हैं और समंदर चाँद की लय पर धीरे-धीरे हिलता है।",
            "प्रकृति की हर शांत क्रिया में एक अनोखी सादगी और गहरा सुकून छुपा होता है।",
            "अंधेरे की नरम गोद में पूरा संसार बहुत धीरे-धीरे विश्राम करता है।",
        ),
        (
            "बादल आसमान में कैसे ठहरते हैं",
            "लाखों नन्हीं, बेहद हल्की बूँदें शाम की गुनगुनी हवा पर तैरते हुए रूई जैसे कोमल बादल बनाती हैं।",
            "जैसे ही खेतों की गर्मी शांत होती है, बादल और भी धीरे-धीरे क्षितिज की ओर सरकने लगते हैं।",
            "आसमान पूरी रात के लिए एक ठंडी और शांत चादर बन जाता है।",
        ),
        (
            "हाथ से कागज़ बनाने की शांत कला",
            "पहाड़ों की शांत घाटियों में कारीगर ठंडे झरने के पानी में जाली डुबोकर बहुत धीरे से कागज़ बनाते थे।",
            "गीली परतें मोटे ऊन के कपड़ों के बीच चुपचाप सूखती थीं, बिना किसी शोर या जल्दबाज़ी के।",
            "ऐसे शांत काम हमें याद दिलाते हैं कि धीमेपन में कितनी मिठास होती है।",
        ),
    ],
    "nature_and_wildlife": [
        (
            "शाम के बाद देवदार की धुंध",
            "ऊँचे देवदार के पेड़ शाम की ठंडी ओस को सहेज लेते हैं, और जंगल की पगडंडियाँ बिल्कुल शांत हो जाती हैं।",
            "दूर कहीं एक छोटा झरना गोल पत्थरों को धीरे-धीरे सहलाता हुआ आगे बहता रहता है।",
            "मुलायम काई, पत्तियों और सोते हुए पेड़ों पर मीठी रात चुपचाप उतर आती है।",
        ),
        (
            "चाँदनी में शांत समुद्री पोखर",
            "पत्थरों के बीच बने शांत छोटे तालाबों में तारों की परछाईं बिल्कुल स्थिर दर्पण सी चमकती है।",
            "ठंडी समुद्री हवा धीरे से किनारों को छूकर लौट जाती है, और दूर लहरें मुलायम गीत सा गुनगुनाती हैं।",
            "समुद्र का पूरा किनारा धीमी, गहरी और सुकून भरी साँस लेता प्रतीत होता है।",
        ),
        (
            "घास के मैदान में जुगनुओं की धीमी रोशनी",
            "गर्मियों की नरम घास से मीठी खुशबू उठती है, और नन्हें जुगनू धीरे-धीरे चमकते और बुझते रहते हैं।",
            "इस मैदान में कोई जल्दी नहीं है... रोशनी आती है, ठहरती है, और फिर अंधेरे में प्यार से घुल जाती है।",
            "धीमी हवा आधी रात तक घास को हल्के झूले की तरह झुलाती रहती है।",
        ),
    ],
    "educational_podcasts": [
        (
            "एक शांत पथप्रदर्शक के पन्ने",
            "आज रात आइए, पुराने नक्शों, कम्पास और तारों को देखकर रास्ता खोजने की शांत कला के बारे में सुनें।",
            "सदियों पहले यात्री केवल जाने-पहचाने सितारों के भरोसे शांत रातों में आराम से आगे बढ़ते थे।",
            "सुंदर सवाल भी अब सुबह की रोशनी तक प्यार से आराम कर सकते हैं।",
        ),
        (
            "पुल हवा की आवाज़ कैसे सुनते हैं",
            "लंबे पुल शाम की हल्की हवा के साथ थोड़ा झुककर, हर दबाव को एक शांत लय में बदल देते हैं।",
            "हर रस्सी और पत्थर की मेहराब मिलकर शांत पानी के ऊपर संतुलन बनाए रखती है।",
            "वही शांत संतुलन पूरी रात खामोशी से सबका ध्यान रखता है।",
        ),
        (
            "पुरानी लाइब्रेरी की खामोश दुनिया",
            "मोटी दीवारों और लकड़ी की अलमारियों के कारण पुरानी लाइब्रेरी में हर आवाज़ अपने आप धीमी पड़ जाती है।",
            "हज़ारों किताबें हर अनावश्यक शोर को सोख लेती हैं, जिससे वहाँ सिर्फ़ सुकून भरी शांति बचती है।",
            "कल सुबह तक सारा ज्ञान चुपचाप अपनी जगह पर आराम करेगा।",
        ),
    ],
}


def _select_variant(
    category: str,
    exclude_titles: list[str],
    variation_index: int,
    variant_table: dict[str, list[tuple[str, str, str, str]]] | None = None,
) -> tuple[str, tuple[str, str, str, str]]:
    table = variant_table or _CATEGORY_VARIANTS
    excluded = {t.strip().lower() for t in exclude_titles if t.strip()}
    variants = table.get(category) or table["space_and_astronomy"]

    # First try unseen variants within the requested category, rotated by variation_index.
    for offset in range(len(variants)):
        candidate = variants[(variation_index + offset) % len(variants)]
        if candidate[0].lower() not in excluded:
            return category, candidate

    # If all variants in this category were heard, fall through to unseen variants elsewhere.
    other_categories = [key for key in table if key != category]
    for cat_offset in range(len(other_categories)):
        other_cat = other_categories[(variation_index + cat_offset) % len(other_categories)]
        for candidate in table[other_cat]:
            if candidate[0].lower() not in excluded:
                return other_cat, candidate

    # Final fallback if every single template title was excluded.
    return category, variants[variation_index % len(variants)]


class LocalCalmAIProvider(AIProvider):
    """Deterministic calm bedtime template provider used when no live LLM key is set."""

    @property
    def provider_name(self) -> str:
        return "local_template"

    async def generate_content(
        self, request: ContentGenerationRequest
    ) -> GeneratedContentDraft:
        is_hindi = request.language_code == "hi"
        variant_table = _HINDI_CATEGORY_VARIANTS if is_hindi else _CATEGORY_VARIANTS
        selected_category, (base_title, opening, middle, closing) = _select_variant(
            request.category,
            request.exclude_titles,
            request.variation_index,
            variant_table=variant_table,
        )
        topic_clean = request.topic.strip()
        style = request.narration_style.value
        stage = request.session_stage.value

        if is_hindi:
            title = (
                f"{base_title}: {topic_clean}"
                if topic_clean and topic_clean.lower() not in base_title.lower()
                else base_title
            )
            topic_label = topic_clean or base_title
            breath_cue = (
                "एक लंबी, धीमी साँस अंदर लें... और बहुत आराम से बाहर छोड़ें।"
                if style in {"whispered", "calm"}
                else "आराम से लेट जाइए और अपने पूरे शरीर को हल्का छोड़ दीजिए।"
            )
            chunks = [
                (
                    f"{breath_cue} अपने कंधों को नीचे गिरने दीजिए, जबड़े को ढीला कीजिए, "
                    f"और पलकों को बिना ज़ोर के हल्का बंद रहने दीजिए। आज रात की हमारी लंबी और कोमल "
                    f"कहानी {topic_label} की शांत दुनिया में आपका स्वागत करती है। अभी किसी काम की "
                    f"जल्दी नहीं है... सुबह तक दुनिया आराम से इंतज़ार करेगी। {opening}"
                ),
                (
                    f"जैसे-जैसे आप इस शांत दृश्य के और भीतर उतरते हैं, हर छोटे विवरण को बिना जल्दी "
                    f"किए महसूस कीजिए। ठंडी हवा की हल्की छुअन, हल्की रोशनी की मुलायम आभा, और "
                    f"आसपास फैला हुआ वह गहरा सन्नाटा जैसे आपको किसी सुरक्षित आगोश में ले रहा हो। "
                    f"{middle} हर शब्द को दूर पानी पर तैरते दीये की तरह धीरे से बह जाने दीजिए।"
                ),
                (
                    "इस पल में रुककर देखिए कि आपके आसपास कितनी शांति मौजूद है। दिन भर जो आवाज़ें, "
                    "संदेश और विचार लगातार चलते रहे, वे सब अब धीरे-धीरे किसी पुराने कमरे की तरह "
                    "पीछे छूटते जा रहे हैं। जैसे दूर कहीं पेड़ों की डालियाँ शाम की धीमी हवा में "
                    "एक-समान लय से झूलती हैं, वैसे ही आपका मन भी अब अपने स्वाभाविक और शांत संतुलन "
                    "में लौट रहा है।"
                ),
                (
                    "अब समय की रफ़्तार और भी धीमी पड़ चुकी है। यहाँ कोई घड़ी आपको आगे नहीं धकेल रही, "
                    "और न किसी अगले पन्ने की उत्सुकता आपको जगाकर रख रही है। दूर आसमान में चाँदनी "
                    "हल्के बादलों को चुपचाप छूकर आगे बढ़ रही है। हर साँस के साथ आप थोड़ा और हल्का, "
                    "थोड़ा और गर्माहट भरा, और थोड़ा और सुरक्षित महसूस करते जा रहे हैं।"
                ),
                (
                    "एक बार फिर बहुत प्यार से लंबी साँस अंदर लीजिए... एक, दो, तीन, चार... और फिर "
                    "धीरे-धीरे पूरी थकान के साथ बाहर छोड़ दीजिए। माथे की हर सिलवट शांत हो रही है। "
                    "हाथ और पैर बिस्तर पर एक मीठी, आरामदायक गर्माहट में डूबते जा रहे हैं। जो कुछ "
                    "आज पूरा हुआ वह अच्छा था, और जो बाकी है वह कल की ताज़ी सुबह के लिए सुरक्षित रखा है।"
                ),
                (
                    f"{closing} चारों ओर केवल गहरा सुकून, ठंडी शांत हवा और हल्की रात की चादर "
                    "बची है। कोई आवाज़ आपसे कुछ नहीं माँग रही... बस धीरे-धीरे साँस चलने दीजिए और "
                    "नींद की नरम गोद में उतर जाइए। शुभ रात्रि... कल सुबह तक सब कुछ शांत रहेगा।"
                ),
            ]
            extra_hindi_chapters = [
                (
                    "बाहर की दुनिया धीरे-धीरे और गहरी नींद में उतर रही है। दूर के रास्ते सुनसान "
                    "और शांत हैं, खिड़कियों पर पीली रोशनियाँ धीमी पड़ चुकी हैं, और रात के आसमान में "
                    "तारे बिना कोई आवाज़ किए पहरा दे रहे हैं। इसी स्थिर खामोशी में आपका मन भी "
                    "चैन से आराम कर सकता है।"
                ),
                (
                    "अगर कोई छोटा सा विचार फिर भी गुज़र जाए, तो बस मुस्कुराकर उसे हल्के बादल "
                    "की तरह आगे जाने दीजिए। आप उसे रोककर रखने की ज़रूरत महसूस नहीं करते। "
                    "हर बाहर जाती साँस के साथ केवल शांति और मीठा विश्राम भीतर ठहर रहा है।"
                ),
                (
                    "कल्पना कीजिए कि आपके चारों ओर एक कोमल और शांत नीली धुंध फैली है, जिसमें "
                    "न कोई चिंता प्रवेश कर सकती है और न कोई जल्दबाज़ी। यहाँ केवल आपकी धीमी साँस, "
                    "गर्म कंबल और अनंत आराम मौजूद है।"
                ),
            ]
            desired_chunks = max(6, min(9, request.chunk_count))
            for idx in range(desired_chunks - len(chunks)):
                chunks.insert(-1, extra_hindi_chapters[idx % len(extra_hindi_chapters)])

            description = (
                f"{base_title} पर आधारित एक लंबी, शांत और सुकून भरी हिन्दी सोने की कहानी।"
            )
            model_version = "1.3.0"
            prompt_version = "v3"
        else:
            title = (
                f"{base_title}: {topic_clean.title()}"
                if topic_clean and topic_clean.lower() not in base_title.lower()
                else base_title
            )
            topic_label = topic_clean or selected_category.replace("_", " ")
            chunks = [
                (
                    f"Settle deeply into your pillow and let your shoulders drop away from your ears. "
                    f"Unclench your jaw, soften the space between your brows, and allow your eyelids "
                    f"to rest without effort. In a {style} evening tone, tonight's unhurried bedtime "
                    f"journey explores {topic_label}. There is nowhere left to go and nothing left to "
                    f"solve until morning. {opening}"
                ),
                (
                    f"Take your time stepping further into this peaceful setting, noticing the quiet "
                    f"textures that ordinary daylight rushes past. Cool evening air lingers along the "
                    f"edges of the scene, amber light rests softly without glare, and distant sounds "
                    f"settle into a gentle background hum. {middle} There is no need to hold onto "
                    f"every single word; let each sentence drift smoothly past like lantern light "
                    f"across dark, still water."
                ),
                (
                    f"During this {stage.replace('_', ' ')} chapter of your night, notice how steady "
                    "and reassuring the silence feels. Every message, checklist, and hurried errand "
                    "from earlier today now sits safely behind a softly latched door. Like tall trees "
                    "swaying lazily in a slow midnight breeze, your thoughts can soften into a gentler, "
                    "wider rhythm where nothing demands urgency or effort."
                ),
                (
                    "Far above the rooftops, pale ribbons of high cloud drift patiently across a wide "
                    "indigo sky. Stars appear one by one in calm clarity, keeping the exact same steady "
                    "promise they have kept across countless quiet evenings before tonight. Picture the "
                    "cool stillness wrapping comfortably around the valley below, softening sharp lines "
                    "into gentle shadows and deep blue peace."
                ),
                (
                    "Take one slow, easy breath in... and let an even longer breath fall quietly out. "
                    "Feel the bed holding your full weight effortlessly, supporting your shoulders, "
                    "your arms, and your legs with warm, steady comfort. What went well today can rest "
                    "quietly in gratitude, and whatever remains unfinished will wait patiently for "
                    "rested morning light."
                ),
                (
                    f"{closing} Around you, only gentle hush, warm shelter, and unbroken stillness "
                    "remain. Let your breathing stay slow and easy, releasing every last thread of "
                    "effort as night settles softly around you. Good night, and rest deeply until morning."
                ),
            ]
            extra_en_chapters = [
                (
                    "Outside in the quiet dark, every distant street and garden path has emptied into "
                    "rest. Windows dim gently one by one, leaving only the steady breath of cool night "
                    "air brushing past leaves and stone. Inside, your room stays warm, dim, and wholly "
                    "peaceful."
                ),
                (
                    "If a stray thought wanders through for a moment, you do not need to chase it or "
                    "argue with it. Watch it drift lazily past like a pale leaf floating downstream on "
                    "quiet water, widening softly and disappearing out of sight while you stay completely "
                    "at ease."
                ),
                (
                    "Picture a soft velvet quiet settling smoothly over every corner of your mind. "
                    "No alarm calls right now, no clock asks you to hurry, and each slow exhale carries "
                    "you a little farther into deep, restorative calm."
                ),
            ]
            desired_chunks = max(6, min(9, request.chunk_count))
            for idx in range(desired_chunks - len(chunks)):
                chunks.insert(-1, extra_en_chapters[idx % len(extra_en_chapters)])

            description = (
                f"A long, deeply calm {style} bedtime script inspired by {topic_label}."
            )
            model_version = "1.3.0"
            prompt_version = "v3"

        body_text = "\n\n".join(chunks)
        return GeneratedContentDraft(
            title=title[:120],
            description=description,
            body_text=body_text,
            chunks=chunks,
            category=selected_category,
            provider_name=self.provider_name,
            model_name="sleepflow-calm-template-v1",
            model_version=model_version,
            prompt_version=prompt_version,
            input_tokens=0,
            output_tokens=len(body_text.split()),
            estimated_cost_usd=0.0,
            latency_ms=1,
            safety_metadata={"source": "local_template", "language_code": request.language_code},
        )

    async def classify_intent(self, transcript: str) -> dict[str, Any]:
        lowered = transcript.strip().lower()
        for keyword, intent in (
            ("stop", "stop"),
            ("pause", "pause"),
            ("next", "next"),
            ("repeat", "repeat"),
            ("shorter", "shorter"),
            ("calmer", "calmer"),
            ("slower", "slower"),
            ("start", "start"),
            ("रुको", "stop"),
            ("बंद", "stop"),
            ("अगला", "next"),
            ("दोहराओ", "repeat"),
            ("धीमा", "slower"),
            ("शांत", "calmer"),
            ("शुरू", "start"),
        ):
            if keyword in lowered:
                return {"intent": intent, "parameters": {}}
        return {"intent": "unknown", "parameters": {}}
