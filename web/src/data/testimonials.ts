import type { GlobeTestimonial } from "../components/TestimonialGlobe";

function makeAvatarSvg(bg1: string, bg2: string, skin: string, hair: string, shirt: string, initials: string): string {
  const svg = `<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 120 120">
    <defs>
      <linearGradient id="g" x1="0" y1="0" x2="1" y2="1">
        <stop offset="0%" stop-color="${bg1}"/>
        <stop offset="100%" stop-color="${bg2}"/>
      </linearGradient>
    </defs>
    <rect width="120" height="120" fill="url(#g)"/>
    <circle cx="60" cy="118" r="44" fill="${shirt}"/>
    <circle cx="60" cy="52" r="26" fill="${skin}"/>
    <path d="M34 50c0-18 12-30 26-30s26 12 26 30c-4-10-14-16-26-16s-22 6-26 16z" fill="${hair}"/>
    <circle cx="50" cy="53" r="3" fill="#0f172a"/>
    <circle cx="70" cy="53" r="3" fill="#0f172a"/>
    <path d="M51 64c3 4 15 4 18 0" fill="none" stroke="#0f172a" stroke-width="2.6" stroke-linecap="round"/>
    <text x="60" y="108" text-anchor="middle" font-family="sans-serif" font-size="13" font-weight="700" fill="rgba(255,255,255,0.85)">${initials}</text>
  </svg>`;
  return `data:image/svg+xml;utf8,${encodeURIComponent(svg)}`;
}

export const QUICK_MAP_TESTIMONIALS: GlobeTestimonial[] = [
  {
    id: "maya-sf",
    quote:
      "We used Quick Map across an entire weekend in Big Sur. Even when cell bars vanished, the offline Bluetooth relay pinned our camper and kept our circle synced.",
    name: "Maya Lin",
    role: "Product Designer",
    company: "Coastal Club",
    city: "San Francisco",
    country: "US",
    lat: 37.7749,
    lng: -122.4194,
    rating: 5,
    tone: 1,
    image: makeAvatarSvg("#d9f99d", "#4ade80", "#f6c9a8", "#1e293b", "#1a73f7", "ML"),
  },
  {
    id: "sora-tokyo",
    quote:
      "Finding the shortest fair meetup spot in Shibuya used to take twenty texts. Now Quick Map drops the exact midpoint pin and guides all five of us there in real time.",
    name: "Sora Takahashi",
    role: "Urban Photographer",
    company: "Studio Kaze",
    city: "Tokyo",
    country: "JP",
    lat: 35.6762,
    lng: 139.6503,
    rating: 5,
    tone: 2,
    image: makeAvatarSvg("#bae6fd", "#38bdf8", "#fae0c8", "#0f172a", "#12a854", "ST"),
  },
  {
    id: "liam-london",
    quote:
      "Left my earbuds on a café bench in Shoreditch. Quick Map automatically saved the exact last-disconnected pin when they went in the case and led me straight back.",
    name: "Liam Patel",
    role: "Audio Engineer",
    company: "Thames Sound",
    city: "London",
    country: "UK",
    lat: 51.5072,
    lng: -0.1276,
    rating: 5,
    tone: 3,
    image: makeAvatarSvg("#fde68a", "#fb923c", "#d99b66", "#1c1917", "#0f172a", "LP"),
  },
  {
    id: "jihoon-seoul",
    quote:
      "Battery drain is barely noticeable because it switches from Wi-Fi to full GPS only when I'm moving. Plus the live 3D radar feels silky fast.",
    name: "Ji-hoon Park",
    role: "Cycling Lead",
    company: "Han River Riders",
    city: "Seoul",
    country: "KR",
    lat: 37.5665,
    lng: 126.978,
    rating: 5,
    tone: 4,
    image: makeAvatarSvg("#c7d2fe", "#60a5fa", "#f5d0b5", "#172554", "#12a854", "JP"),
  },
  {
    id: "claire-toronto",
    quote:
      "Our family circle loves the privacy controls. You can pause live sharing with one toggle, share a custom trip chat, and see everyone arrive safely home.",
    name: "Claire Moreau",
    role: "Architecture Fellow",
    company: "Northline",
    city: "Toronto",
    country: "CA",
    lat: 43.6532,
    lng: -79.3832,
    rating: 5,
    tone: 5,
    image: makeAvatarSvg("#bbf7d0", "#34d399", "#f8d4bc", "#7c2d12", "#2563eb", "CM"),
  },
  {
    id: "arjun-mumbai",
    quote:
      "The Play Sound feature saved my phone between couch cushions even when it was on silent. And sharing trip routes in group chat feels effortless.",
    name: "Arjun Mehta",
    role: "Founder",
    company: "Monsoon Labs",
    city: "Mumbai",
    country: "IN",
    lat: 19.076,
    lng: 72.8777,
    rating: 5,
    tone: 1,
    image: makeAvatarSvg("#fed7aa", "#f59e0b", "#c68652", "#0f172a", "#1d4ed8", "AM"),
  },
  {
    id: "hannah-berlin",
    quote:
      "Clean, luminous design with zero clutter. I love opening Quick Map on a sunny walk and seeing which friends are grabbing coffee nearby.",
    name: "Hannah Weber",
    role: "Creative Director",
    company: "Mitte Press",
    city: "Berlin",
    country: "DE",
    lat: 52.52,
    lng: 13.405,
    rating: 5,
    tone: 2,
    image: makeAvatarSvg("#e0f2fe", "#22d3ee", "#f9d7c2", "#92400e", "#10b981", "HW"),
  },
  {
    id: "lucas-sydney",
    quote:
      "Low-battery auto-pins at 15%, 10%, and 5% gave me total peace of mind on coastal hikes. Even if a phone shuts off, your friends still see your last safe pin.",
    name: "Lucas Reed",
    role: "Surf Guide",
    company: "Bondi Co.",
    city: "Sydney",
    country: "AU",
    lat: -33.8688,
    lng: 151.2093,
    rating: 5,
    tone: 3,
    image: makeAvatarSvg("#d1fae5", "#10b981", "#e9b892", "#451a03", "#1e40af", "LR"),
  },
];
