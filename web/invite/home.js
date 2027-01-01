// Runs before the page is drawn. Nothing here sends the invite anywhere.
"use strict";

const texts = {
  cs: {
    page_title: "Sekera: společné výdaje s přáteli",
    invite_title: "Máte pozvánku do skupiny v Sekeře",
    invite_what: "Sekera je svobodná aplikace na společné výdaje. Bez účtu a zdarma.",
    invite_app: "Otevřít v Sekeře",
    invite_web: "Pokračovat v prohlížeči",
    invite_browser: "Nic se neinstaluje. Funguje na telefonu i na počítači.",
    invite_iphone: "Chcete mít Sekeru na ploše? Zkopírujte si tento odkaz, nejdřív Sekeru nainstalujte a odkaz vložte tam. Aplikace na ploše nevidí skupiny, ke kterým jste se přidali v Safari.",
    invite_install: "Nemáte ještě aplikaci pro Android? Nejdřív si ji nainstalujte, pak se vraťte sem a klepněte na tlačítko.",
    invite_more: "Co je Sekera a jak si ji nainstaluji?",
    invite_secret: "Odkaz nikomu nepřeposílejte: kdo ho má, může skupinu číst i měnit.",
    title: "Kdo má u koho sekeru?",
    lead: "Rozdělte si s přáteli výdaje za výlet, byt nebo oslavu. Každý zapíše, co zaplatil, a Sekera spočítá zbytek.",
    start: "Začít používat Sekeru",
    facts: "Zdarma a s otevřeným kódem. Bez účtu a bez reklam.",
    bill_text: "Příklad: Jana zaplatila 90 eur za chatu, Petr 45 za jídlo, Eva 15 za benzín. Eva tedy pošle Janě 35 eur a Petr pošle Janě 5 eur.",
    bill_trip: "Víkend na horách", bill_hut: "Chata", bill_jana: "zaplatila Jana", bill_food: "Jídlo", bill_petr: "zaplatil Petr", bill_fuel: "Benzín", bill_eva: "zaplatila Eva", bill_result: "Kdo komu zaplatí",
    known: "V tomto prohlížeči jste už Sekeru otevřeli.", known_open: "Otevřít Sekeru",
    use: "Tři způsoby, jak Sekeru používat",
    use_mix: "Všechny fungují dohromady: část skupiny může být v prohlížeči a část v aplikaci.",
    best: "Nejlepší pro toto zařízení",
    browser: "V prohlížeči", browser_what: "Nic se neinstaluje. Skupinu založíte hned, na počítači i na telefonu.", browser_open: "Otevřít v prohlížeči", browser_join: "Mám pozvánku",
    pwa: "Jako aplikace z prohlížeče", pwa_what: "Stejná webová aplikace s vlastní ikonou a oknem. Pro iPhone, Android i počítač, bez obchodu s aplikacemi.",
    pwa_ios_1: "Otevřete Sekeru v Safari tlačítkem níže.", pwa_ios_2: "Klepněte na Sdílet a pak na „Přidat na plochu“.", pwa_ios_3: "Otevřete ji z plochy a teprve tam založte skupinu nebo se přidejte. Skupiny ze Safari tam nejsou vidět.",
    pwa_open: "Otevřete Sekeru tlačítkem níže.", pwa_android: "V nabídce prohlížeče zvolte „Nainstalovat“ nebo „Přidat na plochu“.",
    pwa_computer: "V Chromu, Edgi nebo Bravu klikněte na symbol instalace v adresním řádku. V Safari na Macu zvolte Soubor, „Přidat do Docku“. Některé prohlížeče to neumí.",
    pwa_button: "Otevřít a nainstalovat",
    android: "Aplikace pro Android", android_what: "Navíc vás upozorní, i když je zavřená, a umí sama zálohovat. Pro Android 8 a novější, i bez služeb Googlu.",
    android_zapstore: "Získat na Zapstore", android_apk: "Stáhnout APK", android_how: "Jak se instaluje APK?",
    how: "Jak to funguje",
    how_1: "Založte skupinu", how_1_text: "Pojmenujte ji a přidejte lidi. Sekeru k tomu mít nemusí.",
    how_2: "Pozvěte ostatní", how_2_text: "Ukažte QR kód nebo pošlete odkaz. Každý pak může zapsat, co zaplatil, i bez připojení a v jiných měnách.",
    how_3: "Vyrovnejte se", how_3_text: "Sekera navrhne pár plateb, které všechno vyrovnají. Zaplatíte, jak chcete, a označíte to jako zaplacené.",
    questions: "Otázky",
    q_data: "Kde jsou moje data a kdo je může číst?",
    a_data_1: "V zařízeních vaší skupiny a nikde jinde v čitelné podobě. Změny putují koncově šifrované přes veřejné servery zvané relay, které slouží jen jako poštovní schránka. Sekera nemá žádný vlastní server a nic nesbíráme.",
    a_data_2: "Relay vidí vaši IP adresu, kdy něco posíláte a kolik toho je, ale ne co. Tuto stránku a webovou aplikaci doručuje GitHub a vaši IP adresu vidí také.",
    q_care: "O co se musím postarat?",
    a_care: "O svá data. Nikdo jiný nemá kopii, ze které by vám je obnovil. Občas si uložte zálohu (Nastavení, Záloha) a odkaz s pozvánkou si nechte: sdílenou skupinu vrátí zpět. Prohlížeč může svá data smazat a skupina, kterou jste nesdíleli, je pak pryč. Kdo má odkaz s pozvánkou, může skupinu číst i měnit. Jako většina svobodného softwaru je Sekera bez záruky.",
    q_cost: "Kolik to stojí?", a_cost: "Nic. Sekera je svobodný software s licencí GPL-3.0, bez reklam a bez placené verze.",
    q_which: "Který způsob si mám vybrat?",
    a_which: "Na Androidu aplikaci, pokud chcete upozornění, i když je zavřená, nebo automatické zálohy. Jinak webová aplikace umí téměř totéž. Později můžete přejít jinam: na novém zařízení otevřete pozvánku, nebo tam obnovte zálohu.",
    q_iphone: "Jak dostanu Sekeru na iPhone nebo iPad?",
    iphone_1: "V Safari otevřete sekera.app/app.", iphone_4: "Do skupiny se přidáte tlačítkem Přidat se: naskenujte QR kód, nebo vložte odkaz s pozvánkou.",
    q_apk: "Jak nainstaluji APK na Android?",
    apk_1: "V telefonu klepněte výše na „Stáhnout APK“. Pokud prohlížeč před takovým souborem varuje, přesto ho stáhněte.",
    apk_2: "Otevřete stažený soubor. Napoprvé Android oznámí, že prohlížeč nesmí instalovat aplikace. Klepněte na Nastavení, povolte to a vraťte se zpět.",
    apk_3: "Klepněte na Instalovat. Pokud Google Play Protect varuje před neznámou aplikací, rozbalte podrobnosti a zvolte, že ji přesto chcete nainstalovat.",
    apk_4: "Otevřete Sekeru. Prohlížeči teď můžete povolení zase vzít.",
    apk_updates: "Aktualizace najdete v Sekeře: Nastavení, Aktualizace aplikace. Se Zapstore chodí odtud. Sekeru instalujte jen z této stránky, z GitHubu nebo ze Zapstore.",
    q_block: "Co když Android instalaci zablokuje?",
    block_why: "Google chce během roku 2027 na celém světě blokovat aplikace od vývojářů, kteří se u něj nezaregistrovali. Vývojář Sekery registrovaný není. Nainstalovat ji půjde i potom, jen je potřeba jednou projít nastavením:",
    block_1: "Zapněte v telefonu možnosti pro vývojáře.",
    block_2: "Povolte v nich aplikace od neověřených vývojářů. Pokud vás k tomu právě někdo navádí po telefonu, přestaňte: je to častý podvod.",
    block_3: "Restartujte telefon a odemkněte ho.",
    block_4: "Počkejte jeden den a pak to potvrďte otiskem prstu, obličejem nebo PINem.",
    block_5: "Zvolte povolení natrvalo, ne na 7 dní. Jinak se Sekera později nepůjde aktualizovat.",
    block_or: "Názvy v nabídkách se mohou lišit. Nebo Sekeru používejte v prohlížeči, tam se nic neblokuje.",
    q_money: "Umí Sekera posílat peníze?", a_money: "Ne. Jen si pamatuje, kdo komu dluží. Zaplatíte hotově nebo přes banku a označíte to jako zaplacené.",
    q_name: "Proč se jmenuje Sekera?", a_name: "Protože mít u někoho sekeru znamená dlužit mu peníze.",
    source: "Zdrojový kód", problem: "Nahlásit problém",
  },
  sk: {
    page_title: "Sekera: spoločné výdavky s priateľmi",
    invite_title: "Máte pozvánku do skupiny v Sekere",
    invite_what: "Sekera je slobodná aplikácia na spoločné výdavky. Bez účtu a zadarmo.",
    invite_app: "Otvoriť v Sekere",
    invite_web: "Pokračovať v prehliadači",
    invite_browser: "Nič sa neinštaluje. Funguje na telefóne aj na počítači.",
    invite_iphone: "Chcete mať Sekeru na ploche? Skopírujte si tento odkaz, najprv Sekeru nainštalujte a odkaz vložte tam. Aplikácia na ploche nevidí skupiny, ku ktorým ste sa pridali v Safari.",
    invite_install: "Nemáte ešte aplikáciu pre Android? Najprv si ju nainštalujte, potom sa vráťte sem a ťuknite na tlačidlo.",
    invite_more: "Čo je Sekera a ako si ju nainštalujem?",
    invite_secret: "Odkaz nikomu nepreposielajte: kto ho má, môže skupinu čítať aj meniť.",
    title: "Kto má u koho sekeru?",
    lead: "Rozdeľte si s priateľmi výdavky za výlet, byt alebo oslavu. Každý zapíše, čo zaplatil, a Sekera vypočíta zvyšok.",
    start: "Začať používať Sekeru",
    facts: "Zadarmo a s otvoreným kódom. Bez účtu a bez reklám.",
    bill_text: "Príklad: Jana zaplatila 90 eur za chatu, Petr 45 za jedlo, Eva 15 za benzín. Eva teda pošle Jane 35 eur a Petr pošle Jane 5 eur.",
    bill_trip: "Víkend na horách", bill_hut: "Chata", bill_jana: "zaplatila Jana", bill_food: "Jedlo", bill_petr: "zaplatil Petr", bill_fuel: "Benzín", bill_eva: "zaplatila Eva", bill_result: "Kto komu zaplatí",
    known: "V tomto prehliadači ste už Sekeru otvorili.", known_open: "Otvoriť Sekeru",
    use: "Tri spôsoby, ako Sekeru používať",
    use_mix: "Všetky fungujú spolu: časť skupiny môže byť v prehliadači a časť v aplikácii.",
    best: "Najlepšie pre toto zariadenie",
    browser: "V prehliadači", browser_what: "Nič sa neinštaluje. Skupinu založíte hneď, na počítači aj na telefóne.", browser_open: "Otvoriť v prehliadači", browser_join: "Mám pozvánku",
    pwa: "Ako aplikácia z prehliadača", pwa_what: "Tá istá webová aplikácia s vlastnou ikonou a oknom. Pre iPhone, Android aj počítač, bez obchodu s aplikáciami.",
    pwa_ios_1: "Otvorte Sekeru v Safari tlačidlom nižšie.", pwa_ios_2: "Ťuknite na Zdieľať a potom na „Pridať na plochu“.", pwa_ios_3: "Otvorte ju z plochy a až tam založte skupinu alebo sa pridajte. Skupiny zo Safari tam nevidno.",
    pwa_open: "Otvorte Sekeru tlačidlom nižšie.", pwa_android: "V ponuke prehliadača zvoľte „Nainštalovať“ alebo „Pridať na plochu“.",
    pwa_computer: "V Chrome, Edge alebo Brave kliknite na symbol inštalácie v paneli s adresou. V Safari na Macu zvoľte Súbor, „Pridať do Docku“. Niektoré prehliadače to nevedia.",
    pwa_button: "Otvoriť a nainštalovať",
    android: "Aplikácia pre Android", android_what: "Navyše vás upozorní, aj keď je zatvorená, a vie sama zálohovať. Pre Android 8 a novší, aj bez služieb Googlu.",
    android_zapstore: "Získať na Zapstore", android_apk: "Stiahnuť APK", android_how: "Ako sa inštaluje APK?",
    how: "Ako to funguje",
    how_1: "Založte skupinu", how_1_text: "Pomenujte ju a pridajte ľudí. Sekeru na to mať nemusia.",
    how_2: "Pozvite ostatných", how_2_text: "Ukážte QR kód alebo pošlite odkaz. Každý potom môže zapísať, čo zaplatil, aj bez pripojenia a v iných menách.",
    how_3: "Vyrovnajte sa", how_3_text: "Sekera navrhne pár platieb, ktoré všetko vyrovnajú. Zaplatíte, ako chcete, a označíte to ako zaplatené.",
    questions: "Otázky",
    q_data: "Kde sú moje údaje a kto ich môže čítať?",
    a_data_1: "V zariadeniach vašej skupiny a nikde inde v čitateľnej podobe. Zmeny putujú šifrované medzi koncovými zariadeniami cez verejné servery zvané relay, ktoré slúžia len ako poštová schránka. Sekera nemá žiadny vlastný server a nič nezbierame.",
    a_data_2: "Relay vidia vašu IP adresu, kedy niečo posielate a koľko toho je, ale nie čo. Túto stránku a webovú aplikáciu doručuje GitHub a vašu IP adresu vidí tiež.",
    q_care: "O čo sa musím postarať?",
    a_care: "O svoje údaje. Nikto iný nemá kópiu, z ktorej by vám ich obnovil. Občas si uložte zálohu (Nastavenia, Záloha) a odkaz s pozvánkou si nechajte: zdieľanú skupinu vráti späť. Prehliadač môže svoje údaje vymazať a skupina, ktorú ste nezdieľali, je potom preč. Kto má odkaz s pozvánkou, môže skupinu čítať aj meniť. Ako väčšina slobodného softvéru je Sekera bez záruky.",
    q_cost: "Koľko to stojí?", a_cost: "Nič. Sekera je slobodný softvér s licenciou GPL-3.0, bez reklám a bez platenej verzie.",
    q_which: "Ktorý spôsob si mám vybrať?",
    a_which: "Na Androide aplikáciu, ak chcete upozornenia, aj keď je zatvorená, alebo automatické zálohy. Inak webová aplikácia vie takmer to isté. Neskôr môžete prejsť inam: na novom zariadení otvorte pozvánku, alebo tam obnovte zálohu.",
    q_iphone: "Ako dostanem Sekeru na iPhone alebo iPad?",
    iphone_1: "V Safari otvorte sekera.app/app.", iphone_4: "Do skupiny sa pridáte tlačidlom Pridať sa: naskenujte QR kód, alebo vložte odkaz s pozvánkou.",
    q_apk: "Ako nainštalujem APK na Android?",
    apk_1: "V telefóne ťuknite vyššie na „Stiahnuť APK“. Ak prehliadač pred takým súborom varuje, aj tak ho stiahnite.",
    apk_2: "Otvorte stiahnutý súbor. Prvýkrát Android oznámi, že prehliadač nesmie inštalovať aplikácie. Ťuknite na Nastavenia, povoľte to a vráťte sa späť.",
    apk_3: "Ťuknite na Inštalovať. Ak Google Play Protect varuje pred neznámou aplikáciou, rozbaľte podrobnosti a zvoľte, že ju aj tak chcete nainštalovať.",
    apk_4: "Otvorte Sekeru. Prehliadaču teraz môžete povolenie zase vziať.",
    apk_updates: "Aktualizácie nájdete v Sekere: Nastavenia, Aktualizácie aplikácie. So Zapstore chodia odtiaľ. Sekeru inštalujte len z tejto stránky, z GitHubu alebo zo Zapstore.",
    q_block: "Čo ak Android inštaláciu zablokuje?",
    block_why: "Google chce počas roka 2027 na celom svete blokovať aplikácie od vývojárov, ktorí sa uňho nezaregistrovali. Vývojár Sekery registrovaný nie je. Nainštalovať ju pôjde aj potom, len treba raz prejsť nastavením:",
    block_1: "Zapnite v telefóne možnosti pre vývojárov.",
    block_2: "Povoľte v nich aplikácie od neoverených vývojárov. Ak vás na to práve niekto navádza po telefóne, prestaňte: je to častý podvod.",
    block_3: "Reštartujte telefón a odomknite ho.",
    block_4: "Počkajte jeden deň a potom to potvrďte odtlačkom prsta, tvárou alebo PINom.",
    block_5: "Zvoľte povolenie natrvalo, nie na 7 dní. Inak sa Sekera neskôr nebude dať aktualizovať.",
    block_or: "Názvy v ponukách sa môžu líšiť. Alebo Sekeru používajte v prehliadači, tam sa nič neblokuje.",
    q_money: "Vie Sekera posielať peniaze?", a_money: "Nie. Len si pamätá, kto komu dlhuje. Zaplatíte v hotovosti alebo cez banku a označíte to ako zaplatené.",
    q_name: "Prečo sa volá Sekera?", a_name: "Pretože mať u niekoho sekeru znamená dlhovať mu peniaze.",
    source: "Zdrojový kód", problem: "Nahlásiť problém",
  },
};

const page = document.documentElement;
const apple = /iPhone|iPad|iPod/.test(navigator.userAgent) || (navigator.platform === "MacIntel" && navigator.maxTouchPoints > 1);
const device = /Android/.test(navigator.userAgent) ? "android" : apple ? "iphone" : "computer";
const invited = () => /^#[A-Za-z0-9_-]{40,8000}$/.test(location.hash);
page.classList.add("waiting", device);
page.classList.toggle("invited", invited());

/** The web app keeps its language under the same name. */
function language() {
  let chosen = null;
  try { chosen = localStorage.getItem("language"); } catch { /* not allowed in this browser */ }
  return [chosen, navigator.language.slice(0, 2)].find(one => one === "en" || one in texts) ?? "en";
}

document.addEventListener("DOMContentLoaded", () => {
  const all = [...document.querySelectorAll("[data-t]")];
  const english = { page_title: document.title };
  for (const element of all) english[element.dataset.t] = element.textContent;

  function translate() {
    const now = language();
    const own = texts[now] ?? english;
    page.lang = now;
    document.title = own.page_title;
    for (const element of all) element.textContent = own[element.dataset.t] ?? english[element.dataset.t];
    for (const button of document.querySelectorAll("#languages button")) button.setAttribute("aria-pressed", button.lang === now);
  }
  for (const button of document.querySelectorAll("#languages button")) {
    button.addEventListener("click", () => {
      try { localStorage.setItem("language", button.lang); } catch { return; }
      translate();
    });
  }

  function showInvite() {
    page.classList.toggle("invited", invited());
    if (!invited()) return;
    const app = document.getElementById("invite-app");
    const web = document.getElementById("invite-web");
    app.href = "sekera://join" + location.hash;
    web.href = "app/" + location.hash;
    // The other app exists only for Android.
    app.hidden = device !== "android";
    web.classList.toggle("second", device === "android");
  }
  addEventListener("hashchange", showInvite);

  document.getElementById({ android: "android", iphone: "installed", computer: "browser" }[device]).classList.add("first");
  document.querySelector("a[href='#apk-steps']").addEventListener("click", () => { document.getElementById("apk-steps").open = true; });

  // The name of the file contains the version, so ask for it, but only when somebody wants the file. Otherwise the link leads to the list of files.
  const apk = document.getElementById("apk");
  apk.addEventListener("click", async event => {
    event.preventDefault();
    let address = apk.href;
    try {
      const answer = await fetch("https://api.github.com/repos/elkojo/sekera/releases/latest", { signal: AbortSignal.timeout(5000) });
      const file = (await answer.json()).assets.find(one => /^Sekera-v[\d.]+\.apk$/.test(one.name)).browser_download_url;
      if (file.startsWith("https://github.com/elkojo/sekera/releases/download/")) address = file;
    } catch { /* the list of files is good enough */ }
    location.href = address;
  });

  // Not every browser tells which databases there are.
  globalThis.indexedDB?.databases?.().then(found => { document.getElementById("known").hidden = !found.some(one => one.name === "sekera"); }, () => {});

  translate();
  showInvite();
  page.classList.remove("waiting");
});
