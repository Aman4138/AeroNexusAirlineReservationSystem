export type Airport = { code: string; city: string; zone: string };
export type User = { id: number; name: string; email: string; role: string };
export type Flight = {
  id: string;
  number: string;
  origin: string;
  destination: string;
  dep: number;
  arr: number;
  fare: number;
  gate: string;
  state: string;
  taken: string[];
};
export type Passenger = { name: string; bags: number; seats: string[] };
export type Ticket = {
  flight: string;
  number_code: string;
  origin: string;
  destination: string;
  dep: number;
  arr: number;
  gate: string;
  flight_state: string;
  passenger: string;
  seat: string;
  price: number;
  baggage: number;
  code: string;
  checked_in: boolean;
};
export type Entry = { description: string; created: number; pnr?: string };
export type Trip = {
  pnr: string;
  state: string;
  total: number;
  discount: number;
  expires: number;
  now: number;
  events: Entry[];
  payments: { kind: string; amount: number }[];
  tickets: Ticket[];
};
export type Stats = {
  held: number;
  confirmed: number;
  refunds: number;
  sales: number;
  routes: { origin: string; destination: string; sold: number }[];
  activity: Entry[];
};
export async function api<T>(path: string, body?: object): Promise<T> {
  const r = await fetch("/api/v1/" + path, {
    method: body ? "POST" : "GET",
    headers: { "X-Aero": "1", "Content-Type": "application/json" },
    body: body ? JSON.stringify(body) : undefined,
    signal: AbortSignal.timeout(18000),
  });
  const data = await r.text();
  let value;
  try {
    value = data ? JSON.parse(data) : null;
  } catch {
    throw Error("Server unavailable. Try again shortly.");
  }
  if (!r.ok) throw Error(value?.detail || value?.message || "Request failed. Please refresh.");
  return value;
}
export const money = (n: number) => "₹" + n.toLocaleString("en-IN", { maximumFractionDigits: 2 });
export const dateIn = (delta: number, zone = "Asia/Kolkata") =>
  new Date(Date.now() + delta * 86400000).toLocaleDateString("sv-SE", { timeZone: zone });
export const local = (t: number, z: string, day = false) =>
  new Date(t * 1000).toLocaleString("en-GB", {
    timeZone: z,
    ...(day
      ? { day: "numeric", month: "short", year: "numeric" }
      : { hour: "2-digit", minute: "2-digit", hourCycle: "h23" }),
  });
export const duration = (t: number) => Math.floor(t / 3600) + "h " + Math.floor((t % 3600) / 60) + "m";
export const empty = (): Passenger => ({ name: "", bags: 0, seats: [] });
