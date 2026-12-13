import { duration, money, Trip, Flight, Passenger } from "./api";

type IconProps = { size?: number; fill?: string };

function Navigation({ size = 24, fill = "none" }: IconProps) {
  return (
    <svg width={size} height={size} viewBox="0 0 24 24" fill={fill} stroke="currentColor" strokeWidth="2" aria-hidden="true">
      <path d="M3 11l17-8-8 17-2-7-7-2z" />
    </svg>
  );
}

function Jet({ size = 24, fill = "none" }: IconProps) {
  return (
    <svg width={size} height={size} viewBox="0 0 24 24" fill={fill} stroke="currentColor" strokeWidth="2" aria-hidden="true">
      <path d="M22 16.2l-8.1-4.6V5.5c0-1.4-1.1-2.5-2.5-2.5S9 4.1 9 5.5v6.1L2 16v2l7-2.2V20l-2 1v1l4.5-1L16 22v-1l-2-1v-4.2l8 2.2v-2z" />
    </svg>
  );
}

function ChevronRight({ size = 24 }: IconProps) {
  return (
    <svg width={size} height={size} viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" aria-hidden="true">
      <path d="m9 18 6-6-6-6" />
    </svg>
  );
}
type FormatTime = (timestamp: number, airport: string, day?: boolean) => string;
export const logo = (
  <span className="brand">
    <i>
      <Navigation size={21} fill="white" />
    </i>
    Aero<span>Nexus</span>
  </span>
);
export const status = (s: string) => <span className={"badge " + s}>{s.replaceAll("_", " ")}</span>;

export function Passes({ trip, time }: { trip: Trip; time: FormatTime }) {
  return (
    <>
      {trip.tickets.map((t) => (
        <section key={t.code} className="card pass">
          <div className="row">
            {logo}
            <small>
              {trip.state === "CONFIRMED" ? (t.checked_in ? "BOARDING PASS" : "E-TICKET") : trip.state} · DEMO
            </small>
          </div>
          <div className="row panel">
            <div>
              <h2>{t.origin}</h2>
              <strong>{time(t.dep, t.origin)}</strong>
              <p>{time(t.dep, t.origin, true)}</p>
            </div>
            <div>
              <Jet size={24} />
              <p>{t.number_code}</p>
              {t.flight_state !== "SCHEDULED" && status(t.flight_state)}
            </div>
            <div>
              <h2>{t.destination}</h2>
              <strong>{time(t.arr, t.destination)}</strong>
              <p>{time(t.arr, t.destination, true)}</p>
            </div>
          </div>
          <div className="row ticketdata">
            <div>
              <small>TRAVELLER</small>
              <b>{t.passenger}</b>
              <p>{t.code}</p>
            </div>
            <div>
              <small>SEAT</small>
              <b>{t.seat}</b>
            </div>
            <div>
              <small>GATE</small>
              <b>{t.gate}</b>
            </div>
            <div>
              <small>BAG</small>
              <b>{15 + t.baggage} kg</b>
            </div>
            {t.checked_in && trip.state === "CONFIRMED" && (
              <img
                width="90"
                height="90"
                alt="Demo boarding QR"
                src={"/api/v1/bookings/" + trip.pnr + "/qr/" + t.code}
              />
            )}
          </div>
          <p>
            PNR {trip.pnr} · {Number(t.seat[0]) <= 2 ? "Business" : "Economy"} · Simulation only · Not valid
            for travel
          </p>
        </section>
      ))}
    </>
  );
}
export function Cabin({
  flight,
  travellers,
  leg,
  focus,
  pickSeat,
}: {
  flight: Flight;
  travellers: Passenger[];
  leg: number;
  focus: number;
  pickSeat: (s: string) => void;
}) {
  return (
    <>
      <div className="cabin">
        <small>FRONT OF CABIN</small>
        {Array.from({ length: 8 }, (_, i) => (
          <div key={i} className="seatrow">
            {"ABCDEF".split("").map((l) => {
              const s = i + 1 + l,
                owner = travellers.findIndex((p) => p.seats[leg] === s);
              return (
                <button
                  type="button"
                  key={s}
                  disabled={flight.taken.includes(s) || (owner !== -1 && owner !== focus)}
                  className={owner >= 0 ? "selected" : i < 2 ? "premium" : ""}
                  onClick={() => pickSeat(s)}
                >
                  {s}
                </button>
              );
            })}
          </div>
        ))}
      </div>
      <div className="legend">
        <span>Economy</span>
        <span>Business +₹3,200</span>
        <span>Selected</span>
        <span>Taken</span>
      </div>
    </>
  );
}
export function FlightRows({
  flights,
  time,
  select,
  busy,
  count,
}: {
  flights: Flight[];
  time: FormatTime;
  select: (f: Flight) => void;
  busy: boolean;
  count: number;
}) {
  return (
    <>
      {flights.map((f, i) => (
        <article key={f.id} className="card flight">
          <div className="flex carrier">
            <i>
              <Navigation fill="white" />
            </i>
            <div>
              <b>AeroNexus</b>
              <p>{f.number}</p>
            </div>
          </div>
          <div className="timeline">
            <div>
              <strong>{time(f.dep, f.origin)}</strong>
              <p>{f.origin}</p>
            </div>
            <div className="track">
              <span>{duration(f.arr - f.dep)}</span>
              <div>
                <Jet size={16} fill="currentColor" />
              </div>
              <span>{f.state === "DELAYED" ? "Delayed" : "Non-stop"}</span>
            </div>
            <div>
              <strong>{time(f.arr, f.destination)}</strong>
              <p>{f.destination}</p>
            </div>
          </div>
          <div className="fare">
            {i === flights.findIndex((g) => g.fare === Math.min(...flights.map((x) => x.fare))) && (
              <small>LOWEST FARE</small>
            )}
            <strong>{money(f.fare)}</strong>
            <p>per adult</p>
          </div>
          <button className="choose" disabled={busy || 48 - f.taken.length < count} onClick={() => select(f)}>
            {48 - f.taken.length < count ? "Full" : "Select"} <ChevronRight />
          </button>
        </article>
      ))}
    </>
  );
}
