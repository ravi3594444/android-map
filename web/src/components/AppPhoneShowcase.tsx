import * as React from "react";
import anime from "animejs";
import {
  Bluetooth,
  Compass,
  MapPin,
  MessageCircle,
  Navigation,
  Radio,
  ShieldCheck,
  Smartphone,
  Sparkles,
  Users,
  Volume2,
} from "lucide-react";

type ScreenTab = "circle" | "devices" | "meetup" | "trip";

interface FeatureStep {
  id: ScreenTab;
  tag: string;
  title: string;
  cursiveAccent: string;
  description: string;
  highlights: string[];
  icon: React.ReactNode;
}

const FEATURE_STEPS: FeatureStep[] = [
  {
    id: "circle",
    tag: "01 · Live 2D/3D Radar",
    title: "See friends on a living map",
    cursiveAccent: "in real time",
    description:
      "Battery-smart motion sensing pairs Wi-Fi/cell positioning with high-precision GPS only when you move, keeping every friend pin fresh without draining your battery.",
    highlights: ["Instant 2D & 3D tilted map toggle", "Invite friends with a 6-character code", "One-tap live location pause"],
    icon: <Users className="size-5" />,
  },
  {
    id: "devices",
    tag: "02 · Find My Devices",
    title: "Track phones, buds & tags",
    cursiveAccent: "even offline",
    description:
      "Pair Bluetooth earbuds, tablets, and tracker tags. Quick Map auto-pins earbuds when placed in their case, rings misplaced devices at 85% alarm volume, and relays offline Bluetooth sightings.",
    highlights: ["Auto-pins on Bluetooth case disconnect", "Live BLE RSSI proximity distance radar", "Auto cloud checkpoints at 15%, 10% & 5% battery"],
    icon: <Smartphone className="size-5" />,
  },
  {
    id: "meetup",
    tag: "03 · Circles & Meetups",
    title: "Chat & find the fair midpoint",
    cursiveAccent: "effortlessly",
    description:
      "Create group circles like Discord channels for friends or family, share live trip cards, and compute the shortest fair meetup spot between everyone's live locations.",
    highlights: ["Real-time circle & DM messaging", "One-tap shortest group midpoint pin", "Custom profiles, usernames & avatars"],
    icon: <MessageCircle className="size-5" />,
  },
  {
    id: "trip",
    tag: "04 · Trip Co-Pilot & Privacy",
    title: "Smart trips, zero-trust privacy",
    cursiveAccent: "always yours",
    description:
      "Track live pace, distance, and route insights with Gemini AI Trip Co-Pilot—while every cloud record stays secured by Google Sign-In with two-tap permanent data deletion.",
    highlights: ["Live stopwatch & movement telemetry", "AI Trip Co-Pilot destination tips", "In-app Privacy Controls & Delete Cloud Data"],
    icon: <ShieldCheck className="size-5" />,
  },
];

export function AppPhoneShowcase() {
  const [activeTab, setActiveTab] = React.useState<ScreenTab>("circle");
  const [isRinging, setIsRinging] = React.useState(false);
  const screenContentRef = React.useRef<HTMLDivElement | null>(null);
  const phoneFrameRef = React.useRef<HTMLDivElement | null>(null);

  React.useEffect(() => {
    const el = screenContentRef.current;
    if (!el) return;
    anime({
      targets: el,
      opacity: [0.35, 1],
      translateY: [10, 0],
      duration: 360,
      easing: "easeOutCubic",
    });
  }, [activeTab]);

  React.useEffect(() => {
    const frame = phoneFrameRef.current;
    if (!frame) return;
    if (window.matchMedia("(prefers-reduced-motion: reduce)").matches) return;
    const anim = anime({
      targets: frame,
      translateY: [-6, 6],
      duration: 4200,
      direction: "alternate",
      loop: true,
      easing: "easeInOutSine",
    });
    return () => anim.pause();
  }, []);

  return (
    <section id="app-preview" className="relative overflow-hidden bg-[#F7FAFF] py-20 sm:py-28">
      {/* Subtle sunlit emerald & sky atmospheric wash */}
      <div
        aria-hidden="true"
        className="pointer-events-none absolute inset-0"
        style={{
          background:
            "radial-gradient(48% 42% at 22% 48%, rgba(18, 168, 84, 0.08), transparent 72%), radial-gradient(46% 40% at 78% 36%, rgba(26, 115, 247, 0.08), transparent 72%)",
        }}
      />

      <div className="relative mx-auto max-w-6xl px-6">
        {/* Section header pairing Manrope Thin + Dancing Script cursive + Lato */}
        <div className="mx-auto max-w-2xl text-center">
          <p className="font-lato text-xs font-bold uppercase tracking-[0.22em] text-emerald-600">
            Interactive App Walkthrough
          </p>
          <h2 className="mt-3 font-manrope-thin text-4xl tracking-tight text-slate-950 sm:text-5xl">
            Everything you need to stay close{" "}
            <span className="font-cursive font-semibold text-emerald-600">in one tap</span>
          </h2>
          <p className="mt-4 font-lato text-base text-slate-600">
            Tap any feature card—or tap the tabs directly inside the phone—to preview how Quick Map works in daily life.
          </p>
        </div>

        <div className="mt-14 grid items-center gap-12 lg:grid-cols-[minmax(0,380px)_minmax(0,1fr)] lg:gap-16">
          {/* LEFT: Sleek Titanium iPhone Mockup with Interactive Quick Map UI */}
          <div className="flex justify-center">
            <div ref={phoneFrameRef} className="relative w-[312px] sm:w-[332px]">
              {/* Soft ground shadow beneath the floating iPhone */}
              <div
                aria-hidden="true"
                className="pointer-events-none absolute -bottom-7 inset-x-8 h-10 rounded-full bg-slate-900/20 blur-2xl"
              />

              {/* Hardware side buttons */}
              <span aria-hidden="true" className="absolute -left-[3px] top-28 h-7 w-[3px] rounded-l bg-slate-500/80" />
              <span aria-hidden="true" className="absolute -left-[3px] top-40 h-12 w-[3px] rounded-l bg-slate-500/80" />
              <span aria-hidden="true" className="absolute -left-[3px] top-56 h-12 w-[3px] rounded-l bg-slate-500/80" />
              <span aria-hidden="true" className="absolute -right-[3px] top-44 h-16 w-[3px] rounded-r bg-slate-500/80" />

              {/* Brushed Titanium Outer Chassis */}
              <div className="relative rounded-[52px] bg-gradient-to-b from-slate-700 via-slate-900 to-slate-800 p-[11px] shadow-[0_32px_70px_-18px_rgba(15,23,42,0.45),inset_0_1px_1px_rgba(255,255,255,0.35)]">
                {/* Inner Black Bezel & Glass Display */}
                <div className="relative flex h-[646px] flex-col overflow-hidden rounded-[42px] bg-white">
                  {/* iOS Status Bar + Dynamic Island */}
                  <div className="relative z-20 flex items-center justify-between px-6 pb-2 pt-3 text-[11px] font-semibold text-slate-900">
                    <span>9:41</span>
                    <div className="flex h-[24px] w-[96px] items-center justify-end rounded-full bg-black px-2.5 shadow-inner">
                      <span className="size-2.5 rounded-full bg-slate-800 ring-1 ring-slate-700" />
                    </div>
                    <div className="flex items-center gap-1">
                      <span className="h-2.5 w-3.5 rounded-[3px] border border-slate-900 p-[1px]">
                        <span className="block h-full w-full rounded-[1px] bg-emerald-500" />
                      </span>
                    </div>
                  </div>

                  {/* Dynamic Interactive App Viewport */}
                  <div ref={screenContentRef} className="relative flex flex-1 flex-col overflow-hidden">
                    {activeTab === "circle" && <CirclePhoneScreen />}
                    {activeTab === "devices" && (
                      <DevicesPhoneScreen
                        isRinging={isRinging}
                        onToggleRing={() => setIsRinging((r) => !r)}
                      />
                    )}
                    {activeTab === "meetup" && <MeetupPhoneScreen />}
                    {activeTab === "trip" && <TripPhoneScreen />}
                  </div>

                  {/* Interactive Quick Map Bottom Navigation Bar inside the iPhone */}
                  <div className="relative z-20 border-t border-slate-100 bg-white/95 px-2 pb-4 pt-2 backdrop-blur-md">
                    <div className="grid grid-cols-4 gap-1">
                      {(
                        [
                          { id: "circle", label: "Circle", icon: Users },
                          { id: "devices", label: "Devices", icon: Smartphone },
                          { id: "meetup", label: "Meetup", icon: Compass },
                          { id: "trip", label: "Trip", icon: Navigation },
                        ] as const
                      ).map((tab) => {
                        const Icon = tab.icon;
                        const selected = activeTab === tab.id;
                        return (
                          <button
                            key={tab.id}
                            type="button"
                            onClick={() => setActiveTab(tab.id)}
                            className={`flex flex-col items-center gap-0.5 rounded-xl py-1.5 transition ${
                              selected
                                ? "bg-blue-50 text-blue-600"
                                : "text-slate-400 hover:text-slate-700"
                            }`}
                          >
                            <Icon className="size-4" />
                            <span className="font-lato text-[10px] font-bold">{tab.label}</span>
                          </button>
                        );
                      })}
                    </div>
                    {/* iPhone Home Indicator */}
                    <div className="mx-auto mt-2.5 h-1 w-28 rounded-full bg-slate-900/20" />
                  </div>
                </div>
              </div>
            </div>
          </div>

          {/* RIGHT: Interactive Feature Walkthrough Cards */}
          <div className="flex flex-col gap-4">
            {FEATURE_STEPS.map((step) => {
              const isActive = activeTab === step.id;
              return (
                <button
                  key={step.id}
                  type="button"
                  onClick={() => setActiveTab(step.id)}
                  className={`group w-full rounded-2xl border p-5 text-left transition-all duration-200 ${
                    isActive
                      ? "border-emerald-400/70 bg-white shadow-[0_18px_45px_-20px_rgba(18,168,84,0.32)] ring-1 ring-emerald-500/20"
                      : "border-slate-200/80 bg-white/65 hover:border-slate-300 hover:bg-white"
                  }`}
                >
                  <div className="flex items-start gap-4">
                    <div
                      className={`grid size-11 shrink-0 place-items-center rounded-xl transition ${
                        isActive
                          ? "bg-gradient-to-br from-emerald-500 to-blue-600 text-white shadow-md"
                          : "bg-slate-100 text-slate-600 group-hover:bg-emerald-50 group-hover:text-emerald-600"
                      }`}
                    >
                      {step.icon}
                    </div>
                    <div className="min-w-0 flex-1">
                      <p className="font-lato text-[11px] font-bold uppercase tracking-[0.16em] text-emerald-600">
                        {step.tag}
                      </p>
                      <h3 className="mt-1 font-manrope text-xl font-semibold tracking-tight text-slate-950">
                        {step.title}{" "}
                        <span className="font-cursive text-2xl font-semibold text-blue-600">
                          {step.cursiveAccent}
                        </span>
                      </h3>
                      <p className="mt-2 font-lato text-sm leading-relaxed text-slate-600">
                        {step.description}
                      </p>

                      {isActive && (
                        <ul className="mt-3.5 grid gap-1.5 sm:grid-cols-1">
                          {step.highlights.map((bullet) => (
                            <li
                              key={bullet}
                              className="flex items-center gap-2 font-lato text-xs font-medium text-slate-700"
                            >
                              <span className="size-1.5 shrink-0 rounded-full bg-emerald-500" />
                              {bullet}
                            </li>
                          ))}
                        </ul>
                      )}
                    </div>
                  </div>
                </button>
              );
            })}
          </div>
        </div>
      </div>
    </section>
  );
}

/* --- Mini Live Map Canvas Background Shared inside iPhone Screens --- */
function MiniDaylightMap({ children }: { children: React.ReactNode }) {
  return (
    <div className="relative flex-1 overflow-hidden bg-[#E7F5EA]">
      {/* Stylized sunlit parks, river, and clean streets */}
      <svg viewBox="0 0 320 260" preserveAspectRatio="xMidYMid slice" className="absolute inset-0 size-full">
        <rect width="320" height="260" fill="#ECF6EE" />
        <path d="M-10 190 Q 90 140 165 168 T 340 115 L 340 162 Q 190 210 130 195 T -10 232 Z" fill="#BCE3FF" />
        <ellipse cx="75" cy="70" rx="68" ry="42" fill="#CBEFD3" />
        <ellipse cx="255" cy="205" rx="76" ry="44" fill="#CBEFD3" />
        <path d="M0 102 L320 68 M32 0 L122 260 M218 0 L176 260 M0 164 L320 214" stroke="#FFFFFF" strokeWidth="6" strokeLinecap="round" />
        <path d="M0 102 L320 68 M32 0 L122 260" stroke="#DCE8F5" strokeWidth="1.5" />
      </svg>
      {children}
    </div>
  );
}

function CirclePhoneScreen() {
  return (
    <>
      <MiniDaylightMap>
        {/* Top floating status bar inside map */}
        <div className="relative z-10 flex items-center justify-between px-3.5 pt-2">
          <span className="inline-flex items-center gap-1.5 rounded-full bg-white/95 px-2.5 py-1 text-[10px] font-bold text-slate-800 shadow-sm">
            <span className="size-2 rounded-full bg-emerald-500" />
            Live · GPS + Net
          </span>
          <span className="rounded-full bg-white/95 px-2.5 py-1 text-[10px] font-bold text-blue-600 shadow-sm">
            3D Radar
          </span>
        </div>

        {/* Friend Radar Pins */}
        <div className="absolute left-[22%] top-[34%] flex flex-col items-center">
          <div className="relative grid size-10 place-items-center rounded-full border-2 border-white bg-emerald-500 text-xs font-bold text-white shadow-lg">
            <span className="absolute -inset-2 rounded-full border border-emerald-500/40 animate-ping" />
            M
          </div>
          <span className="mt-1 rounded-full bg-white/95 px-2 py-0.5 text-[9px] font-bold text-slate-800 shadow">
            Maya · 320m
          </span>
        </div>

        <div className="absolute right-[18%] top-[28%] flex flex-col items-center">
          <div className="grid size-9 place-items-center rounded-full border-2 border-white bg-blue-600 text-xs font-bold text-white shadow-lg">
            L
          </div>
          <span className="mt-1 rounded-full bg-white/95 px-2 py-0.5 text-[9px] font-bold text-slate-800 shadow">
            Liam · Café
          </span>
        </div>

        <div className="absolute left-[50%] bottom-[16%] -translate-x-1/2">
          <span className="block size-4 rounded-full border-[3px] border-white bg-blue-600 shadow-[0_0_0_8px_rgba(26,115,247,0.22)]" />
        </div>
      </MiniDaylightMap>

      {/* Bottom Sheet matching Quick Map People Sheet */}
      <div className="rounded-t-[24px] bg-white px-4 pb-3 pt-2.5 shadow-[0_-8px_24px_rgba(15,23,42,0.08)]">
        <div className="mx-auto mb-2.5 h-1 w-9 rounded-full bg-slate-200" />
        <div className="flex items-center justify-between">
          <h4 className="font-manrope text-base font-bold text-slate-900">People</h4>
          <span className="rounded-full bg-emerald-50 px-2.5 py-0.5 text-[10px] font-bold text-emerald-700">
            3 online
          </span>
        </div>
        <div className="mt-2.5 space-y-2">
          {[
            { name: "Maya Lin", status: "Walking · 2 min away", badge: "M", color: "bg-emerald-500" },
            { name: "Liam Patel", status: "At Blue Bottle · Live", badge: "L", color: "bg-blue-600" },
            { name: "Sora T.", status: "Cycling · 1.1 km", badge: "S", color: "bg-sky-500" },
          ].map((person) => (
            <div key={person.name} className="flex items-center justify-between rounded-xl bg-slate-50 px-3 py-2">
              <div className="flex items-center gap-2.5">
                <span className={`grid size-8 place-items-center rounded-full text-xs font-bold text-white ${person.color}`}>
                  {person.badge}
                </span>
                <div>
                  <p className="font-manrope text-xs font-bold text-slate-900">{person.name}</p>
                  <p className="font-lato text-[10px] text-slate-500">{person.status}</p>
                </div>
              </div>
              <span className="rounded-lg bg-white px-2 py-1 text-[10px] font-bold text-blue-600 shadow-xs">
                Ping
              </span>
            </div>
          ))}
        </div>
      </div>
    </>
  );
}

function DevicesPhoneScreen({
  isRinging,
  onToggleRing,
}: {
  isRinging: boolean;
  onToggleRing: () => void;
}) {
  return (
    <>
      <MiniDaylightMap>
        <div className="relative z-10 flex items-center justify-between px-3.5 pt-2">
          <span className="inline-flex items-center gap-1 rounded-full bg-white/95 px-2.5 py-1 text-[10px] font-bold text-emerald-700 shadow-sm">
            <Bluetooth className="size-3" />
            BLE Relay ON
          </span>
          <span className="rounded-full bg-white/95 px-2 py-1 text-[10px] font-bold text-slate-700 shadow-sm">
            3 Devices
          </span>
        </div>

        {/* Nearby BLE Proximity Pulse */}
        <div className="absolute left-1/2 top-1/2 -translate-x-1/2 -translate-y-1/2">
          <div className="relative grid size-24 place-items-center rounded-full bg-blue-500/12">
            <span className={`absolute inset-0 rounded-full border-2 border-blue-500/40 ${isRinging ? "animate-ping" : ""}`} />
            <div className="grid size-11 place-items-center rounded-2xl bg-white shadow-lg">
              <Radio className={`size-5 ${isRinging ? "text-emerald-600" : "text-blue-600"}`} />
            </div>
          </div>
          <p className="mt-1.5 text-center text-[10px] font-bold text-slate-800">
            {isRinging ? "Playing 85% Alarm Chime…" : "~1.4 m · Nearby BLE Signal"}
          </p>
        </div>
      </MiniDaylightMap>

      <div className="rounded-t-[24px] bg-white px-4 pb-3 pt-2.5 shadow-[0_-8px_24px_rgba(15,23,42,0.08)]">
        <div className="mx-auto mb-2.5 h-1 w-9 rounded-full bg-slate-200" />
        <div className="flex items-center justify-between">
          <h4 className="font-manrope text-base font-bold text-slate-900">Devices</h4>
          <button
            type="button"
            onClick={onToggleRing}
            className={`inline-flex items-center gap-1 rounded-full px-2.5 py-1 text-[10px] font-bold transition ${
              isRinging ? "bg-red-50 text-red-600" : "bg-blue-600 text-white"
            }`}
          >
            <Volume2 className="size-3" />
            {isRinging ? "Stop Sound" : "Play Sound"}
          </button>
        </div>
        <div className="mt-2.5 space-y-2">
          {[
            { name: "This Android Phone", sub: "84% · Auto-pin at 15/10/5%", pill: "Live" },
            { name: "Studio Buds Pro", sub: "Last disconnected in case · 12m ago", pill: "Pinned" },
            { name: "Backpack BLE Tag", sub: "Offline crowd-relayed nearby", pill: "BLE" },
          ].map((dev) => (
            <div key={dev.name} className="flex items-center justify-between rounded-xl bg-slate-50 px-3 py-2">
              <div className="min-w-0">
                <p className="truncate font-manrope text-xs font-bold text-slate-900">{dev.name}</p>
                <p className="truncate font-lato text-[10px] text-slate-500">{dev.sub}</p>
              </div>
              <span className="ml-2 shrink-0 rounded-md bg-emerald-50 px-2 py-0.5 text-[10px] font-bold text-emerald-700">
                {dev.pill}
              </span>
            </div>
          ))}
        </div>
      </div>
    </>
  );
}

function MeetupPhoneScreen() {
  return (
    <div className="flex flex-1 flex-col bg-[#F5F8FD] px-3.5 pt-2 pb-3">
      <div className="rounded-2xl bg-gradient-to-br from-blue-600 to-emerald-500 p-3.5 text-white shadow-md">
        <div className="flex items-center justify-between">
          <span className="text-[10px] font-bold uppercase tracking-wider text-blue-100">Optimal Midpoint</span>
          <MapPin className="size-4" />
        </div>
        <p className="mt-1 font-manrope text-sm font-bold">Dolores Park Sun Lawn</p>
        <p className="font-lato text-[11px] text-white/90">Fair 6 min avg ETA for 4 friends</p>
      </div>

      <div className="mt-3 flex-1 space-y-2.5 overflow-hidden">
        <p className="font-lato text-[10px] font-bold uppercase tracking-wider text-slate-400">
          Weekend Circle Chat
        </p>
        <div className="max-w-[85%] rounded-2xl rounded-tl-sm bg-white p-2.5 shadow-xs">
          <p className="font-manrope text-[10px] font-bold text-emerald-600">Maya</p>
          <p className="font-lato text-xs text-slate-700">Dropped the midpoint pin! Bringing iced matcha for everyone.</p>
        </div>
        <div className="ml-auto max-w-[85%] rounded-2xl rounded-tr-sm bg-blue-600 p-2.5 text-white shadow-xs">
          <p className="font-lato text-xs">On my way! Live ETA says 5 mins — see you by the south hill.</p>
        </div>
        <div className="rounded-xl border border-emerald-200 bg-emerald-50/80 p-2.5">
          <p className="font-manrope text-[11px] font-bold text-emerald-900">Shared Trip Plan · Coastal Walk</p>
          <p className="font-lato text-[10px] text-emerald-700">4 stops · Tap to follow live route</p>
        </div>
      </div>
    </div>
  );
}

function TripPhoneScreen() {
  return (
    <div className="flex flex-1 flex-col justify-between bg-[#F5F8FD] px-3.5 pt-2 pb-3">
      <div className="space-y-2.5">
        <div className="rounded-2xl bg-white p-3.5 shadow-xs">
          <div className="flex items-center justify-between">
            <span className="font-lato text-[10px] font-bold uppercase tracking-wider text-slate-400">
              Active Trip Stopwatch
            </span>
            <span className="rounded-full bg-emerald-50 px-2 py-0.5 text-[10px] font-bold text-emerald-700">
              Walking
            </span>
          </div>
          <p className="mt-1 font-manrope text-3xl font-bold tabular-nums text-slate-950">00:24:18</p>
          <div className="mt-2 grid grid-cols-2 gap-2 text-center">
            <div className="rounded-xl bg-slate-50 py-1.5">
              <p className="font-manrope text-xs font-bold text-slate-900">1.84 km</p>
              <p className="font-lato text-[10px] text-slate-500">Distance</p>
            </div>
            <div className="rounded-xl bg-slate-50 py-1.5">
              <p className="font-manrope text-xs font-bold text-slate-900">4.6 km/h</p>
              <p className="font-lato text-[10px] text-slate-500">Live pace</p>
            </div>
          </div>
        </div>

        <div className="rounded-2xl border border-blue-100 bg-blue-50/70 p-3">
          <div className="flex items-center gap-1.5 text-blue-700">
            <Sparkles className="size-3.5" />
            <span className="font-manrope text-[11px] font-bold">Gemini Trip Co-Pilot</span>
          </div>
          <p className="mt-1 font-lato text-[11px] leading-relaxed text-slate-700">
            Sunny 21°C ahead. Taking the park ridge saves 4 minutes and keeps you near Liam's pin.
          </p>
        </div>
      </div>

      <div className="rounded-2xl border border-emerald-200/80 bg-white p-3 shadow-xs">
        <div className="flex items-center gap-2">
          <ShieldCheck className="size-4 text-emerald-600" />
          <span className="font-manrope text-xs font-bold text-slate-900">Privacy & Cloud Controls</span>
        </div>
        <p className="mt-1 font-lato text-[10px] text-slate-500">
          Google Sign-In encrypted sync · Pause sharing anytime · Permanent cloud deletion in 2 taps.
        </p>
      </div>
    </div>
  );
}
