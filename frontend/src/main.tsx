import { logo, status, FlightRows, Cabin, Passes } from "./FlightViews";
import { useState, useEffect, useRef, FormEvent } from "react";
import { createRoot } from "react-dom/client";
import {
  PlaneTakeoff,
  ArrowLeftRight,
  ArrowRight,
  ArrowLeft,
  Search,
  UserRound,
  LogOut,
  Armchair,
  Check,
  Clock3,
  ChevronRight,
  ShieldCheck,
  Printer,
  TicketCheck,
  CircleAlert,
  RefreshCw,
  X,
  ChartNoAxesCombined,
} from "lucide-react";
import { api, dateIn, local, money, empty, Airport, Flight, User, Trip, Stats, Passenger } from "./api";
import { Schedule } from "./Schedule";
import { Plane } from "./Plane";
import "@fontsource-variable/dm-sans";
import "@fontsource-variable/manrope";
import "./style.css";

type Page = "search" | "seats" | "trips" | "detail" | "ops";
const route = (from: string, to: string, date: string) =>
  "flights?from=" + from + "&to=" + to + "&date=" + date;
const names = ["Outbound", "Return"];
const bagPrice = 110;
function App() {
  const [page, setPage] = useState<Page>("search"),
    [error, err] = useState(""),
    [info, tell] = useState("");
  const [busy, wait] = useState(false),
    pending = useRef(false);
  const [ports, setPorts] = useState<Airport[]>([]),
    [user, setUser] = useState<User | null>(null);
  const [modal, auth] = useState(""),
    [intent, setIntent] = useState<Page | null>(null);
  const [from, F] = useState("DEL"),
    [to, T] = useState("BOM"),
    [day, D] = useState(dateIn(1)),
    [end, E] = useState(dateIn(4));
  const [count, C] = useState(1),
    [round, R] = useState(false),
    [sort, S] = useState("first");
  const [results, setResults] = useState<Flight[][]>([]),
    [chosen, choose] = useState<Flight[]>([]);
  const [travellers, people] = useState<Passenger[]>([empty()]),
    [focus, focusOn] = useState(0),
    [leg, L] = useState(0);
  const [promo, code] = useState(""),
    key = useRef(crypto.randomUUID());
  const [trips, history] = useState<Trip[]>([]),
    [trip, show] = useState<Trip | null>(null);
  const [ops, metrics] = useState<Stats | null>(null),
    [manifest, board] = useState<Flight[]>([]);
  const [seconds, tick] = useState(0),
    [query, filter] = useState("");
  const airport = (id: string) => ports.find((p) => p.code === id);
  const city = (id: string) => airport(id)?.city || id;
  const time = (t: number, id: string, date = false) => local(t, airport(id)?.zone || "Asia/Kolkata", date);
  const tripDay = (d: string) =>
    new Date(d + "T12:00:00").toLocaleDateString("en-GB", {
      weekday: "short",
      day: "numeric",
      month: "short",
    });
  function go(p: Page) {
    err("");
    tell("");
    setPage(p);
    window.scrollTo(0, 0);
  }
  async function work(job: () => Promise<void>) {
    if (pending.current) return;
    pending.current = true;
    wait(true);
    err("");
    tell("");
    try {
      await job();
    } catch (e) {
      err((e as Error).message);
      if ((e as Error).message.includes("sign in again")) {
        setUser(null);
        auth("login");
      }
    } finally {
      wait(false);
      pending.current = false;
    }
  }
  function invalidate() {
    setResults([]);
    choose([]);
    err("");
    tell("");
  }
  async function find() {
    if (from === to) throw Error("Origin and destination must be different.");
    if (round && end < day) throw Error("Return date must follow departure.");
    const paths = [route(from, to, day)];
    if (round) paths.push(route(to, from, end));
    setResults(await Promise.all(paths.map((p) => api<Flight[]>(p))));
    choose([]);
  }
  useEffect(() => {
    work(async () => {
      const [a, u] = await Promise.all([api<Airport[]>("airports"), api<User>("me").catch(() => null)]);
      setPorts(a);
      setUser(u);
      await find();
    });
  }, []);
  useEffect(() => {
    if (!trip || trip.state !== "HELD") return;
    const until = Date.now() + (trip.expires - trip.now) * 1000;
    const update = () => tick(Math.max(0, Math.ceil((until - Date.now()) / 1000)));
    update();
    const id = setInterval(update, 1000);
    return () => clearInterval(id);
  }, [trip]);
  async function myTrips() {
    history(await api<Trip[]>("bookings"));
    filter("");
    go("trips");
  }
  async function openTrip(pnr: string) {
    const b = await api<Trip>("bookings/" + pnr);
    show(b);
    go("detail");
  }
  function need(p: Page) {
    if (!user) {
      setIntent(p);
      auth("login");
      return;
    }
    if (p === "trips") work(myTrips);
    else go(p);
  }
  function login(e: FormEvent<HTMLFormElement>) {
    e.preventDefault();
    const body = Object.fromEntries(new FormData(e.currentTarget));
    work(async () => {
      const u = await api<User>(modal, body);
      setUser(u);
      auth("");
      setIntent(null);
      if (intent === "trips") await myTrips();
      else if (intent === "seats") {
        people((a) => a.map((p, i) => (i || p.name ? p : { ...p, name: u.name })));
        go("seats");
      } else if (page !== "search") go("search");
    });
  }
  function select(f: Flight) {
    const selection = [...chosen, f];
    choose(selection);
    if (selection.length === results.length) {
      L(0);
      focusOn(0);
      code("");
      key.current = crypto.randomUUID();
      people(
        Array.from({ length: count }, (_, i) => ({ ...empty(), name: i === 0 && user ? user.name : "" })),
      );
      need("seats");
    }
  }
  function update(i: number, fields: Partial<Passenger>) {
    people((a) => a.map((p, n) => (n === i ? { ...p, ...fields } : p)));
    key.current = crypto.randomUUID();
  }
  function pickSeat(s: string) {
    const seats = [...travellers[focus].seats];
    seats[leg] = s;
    update(focus, { seats });
    const next = travellers.findIndex((p, i) => i !== focus && !p.seats[leg]);
    if (next >= 0) focusOn(next);
  }
  const fares = chosen.reduce((a, f) => a + f.fare * count, 0);
  const extras = travellers.reduce(
    (a, p) =>
      a + p.bags * bagPrice * chosen.length + p.seats.filter((s) => s && Number(s[0]) < 3).length * 3200,
    0,
  );
  const discount = promo === "FLY10" ? Math.min(1500, (fares + extras) * 0.1) : 0;
  const total = Number((fares + extras - discount).toFixed(2));
  function hold(e: FormEvent) {
    e.preventDefault();
    work(async () => {
      if (travellers.some((p) => chosen.some((_, i) => !p.seats[i])))
        throw Error("Choose a seat for every traveller on each flight.");
      const b = await api<Trip>("bookings", {
        key: key.current,
        flights: chosen.map((f) => f.id),
        passengers: travellers,
        promo,
        expected: total,
      });
      show(b);
      go("detail");
      invalidate();
    });
  }
  function action(a: string) {
    if (!trip || (a === "cancel" && !confirm("Cancel the entire booking for all passengers and flights?")))
      return;
    work(async () => {
      const b = await api<Trip>("bookings/" + trip.pnr + "/" + a, {});
      show(b);
      tell(
        (
          {
            pay: "Payment approved. Your tickets are ready.",
            decline: "Demo payment declined. Retry before your hold expires.",
            cancel: "Booking cancelled.",
            checkin: "Check-in complete. Your boarding pass is ready.",
          } as Record<string, string>
        )[a],
      );
    });
  }
  async function operations() {
    const [k, fs] = await Promise.all([api<Stats>("ops"), api<Flight[]>(route(from, to, day))]);
    metrics(k);
    board(fs);
    go("ops");
  }
  function operate(id: string, a: string) {
    if (
      !confirm(
        a === "delay"
          ? "Delay this flight by 30 minutes?"
          : "Cancel this flight and refund all affected bookings in full?",
      )
    )
      return;
    work(async () => {
      await api("ops/" + id + "/" + a, {});
      await operations();
      invalidate();
      tell("Flight updated.");
    });
  }
  const controls = (
    <>
      <label>
        From
        <select
          value={from}
          onChange={(e) => {
            F(e.target.value);
            invalidate();
            board([]);
          }}
        >
          {ports.map((p) => (
            <option key={p.code} value={p.code}>
              {p.city} ({p.code})
            </option>
          ))}
        </select>
      </label>
      <button
        type="button"
        className="swap"
        aria-label="Swap airports"
        onClick={() => {
          F(to);
          T(from);
          invalidate();
          board([]);
        }}
      >
        <ArrowLeftRight size={17} />
      </button>
      <label>
        To
        <select
          value={to}
          onChange={(e) => {
            T(e.target.value);
            invalidate();
            board([]);
          }}
        >
          {ports.map((p) => (
            <option key={p.code} value={p.code}>
              {p.city} ({p.code})
            </option>
          ))}
        </select>
      </label>
      <label>
        Departure
        <input
          type="date"
          required
          min={dateIn(0)}
          max={dateIn(30)}
          value={day}
          onChange={(e) => {
            D(e.target.value);
            if (end < e.target.value) E(e.target.value);
            invalidate();
            board([]);
          }}
        />
      </label>
    </>
  );
  const step = chosen.length >= results.length ? 0 : chosen.length;
  const flights = [...(results[step] || [])]
    .filter((f) => !step || f.dep >= chosen[0].arr + 3600)
    .sort((a, b) => (sort === "price" ? a.fare - b.fare : a.dep - b.dep));
  const alert = error ? (
    <div className="error" role="alert">
      <CircleAlert size={18} />
      {error}
      <button onClick={() => err("")} aria-label="Dismiss">
        <X size={16} />
      </button>
    </div>
  ) : null;
  const back = (name: string, action: () => void) => (
    <button className="back" onClick={action}>
      <ArrowLeft size={16} />
      {name}
    </button>
  );
  function newSearch() {
    go("search");
    choose([]);
    work(find);
  }
  return (
    <>
      <header>
        <div className="wrap nav">
          <button onClick={newSearch}>{logo}</button>
          <nav>
            <button className={["search", "seats"].includes(page) ? "active" : ""} onClick={newSearch}>
              <PlaneTakeoff />
              Book flights
            </button>
            <button
              className={["trips", "detail"].includes(page) ? "active" : ""}
              onClick={() => need("trips")}
            >
              <TicketCheck />
              My trips
            </button>
            {user?.role === "ADMIN" && (
              <button className={page === "ops" ? "active" : ""} onClick={() => work(operations)}>
                <ChartNoAxesCombined />
                Operations
              </button>
            )}
          </nav>
          {user ? (
            <div className="flex">
              <strong>{user.name.split(" ")[0]}</strong>
              <button
                aria-label="Sign out"
                onClick={() =>
                  work(async () => {
                    await api("logout", {});
                    setUser(null);
                    history([]);
                    show(null);
                    metrics(null);
                    setIntent(null);
                    go("search");
                    await find();
                  })
                }
              >
                <LogOut size={17} />
              </button>
            </div>
          ) : (
            <button
              className="outline"
              onClick={() => {
                setIntent(null);
                auth("login");
              }}
            >
              <UserRound />
              Sign in
            </button>
          )}
        </div>
      </header>
      {!modal && alert}
      {page === "search" && (
        <>
          <div className="sky">
            <div className="wrap">
              <div className="copy">
                <small> AERONEXUS &nbsp; / &nbsp; FLIGHT SEARCH</small>
                <h1>Where to next?</h1>
                <p>Direct flights across India and to Dubai.</p>
              </div>
              <Plane />
            </div>
          </div>
          <main className="wrap search">
            <form
              className="card finder"
              onSubmit={(e) => {
                e.preventDefault();
                work(find);
              }}
            >
              <div className="row">
                <div className="tabs">
                  {["One way", "Round trip"].map((t, i) => (
                    <button
                      type="button"
                      key={t}
                      className={round === !!i ? "on" : ""}
                      onClick={() => {
                        R(!!i);
                        invalidate();
                      }}
                    >
                      {t}
                    </button>
                  ))}
                </div>
                <span className="hint">
                  <ShieldCheck />
                  Up to 10 minutes to pay
                </span>
              </div>
              <div className="fields">
                {controls}
                {round && (
                  <label>
                    Return
                    <input
                      type="date"
                      required
                      min={day}
                      max={dateIn(30)}
                      value={end}
                      onChange={(e) => {
                        E(e.target.value);
                        invalidate();
                      }}
                    />
                  </label>
                )}
                <label>
                  Travellers
                  <select
                    value={count}
                    onChange={(e) => {
                      C(+e.target.value);
                      invalidate();
                    }}
                  >
                    {[1, 2, 3, 4].map((n) => (
                      <option key={n} value={n}>
                        {n} adult{n > 1 ? "s" : ""}
                      </option>
                    ))}
                  </select>
                </label>
                <button className="primary" disabled={busy}>
                  <Search />
                  Search
                </button>
              </div>
            </form>
            {step === 1 && (
              <div className="card row picked">
                <b>
                  Outbound · {chosen[0].number} · {time(chosen[0].dep, from)} · {money(chosen[0].fare)}
                </b>
                <button onClick={() => choose([])}>Change</button>
              </div>
            )}
            {results.length > 0 ? (
              <>
                <div className="row heading">
                  <div>
                    <h2>
                      {step === 1 ? "Return · " : ""}
                      {city(step ? to : from)} <span>→</span> {city(step ? from : to)}
                    </h2>
                    <p>
                      {tripDay(step ? end : day)} &nbsp; · &nbsp; {flights.length} non-stop flights &nbsp; ·
                      &nbsp; Local times
                    </p>
                  </div>
                  <select
                    className="sort"
                    aria-label="Sort by"
                    value={sort}
                    onChange={(e) => S(e.target.value)}
                  >
                    <option value="first">Earliest first</option>
                    <option value="price">Lowest fare</option>
                  </select>
                </div>
                <FlightRows flights={flights} time={time} select={select} busy={busy} count={count} />
                {!flights.length && (
                  <div className="card">No eligible flights on this date. Try a later departure.</div>
                )}
              </>
            ) : (
              <div className="card">{busy ? "Loading flights…" : "Search to see flights and prices."}</div>
            )}
            <p className="caption">
              Economy fares include 15 kg checked baggage. Use FLY10 at checkout for 10% off up to ₹1,500.
            </p>
          </main>
        </>
      )}
      {page === "seats" && chosen[leg] && (
        <main className="wrap content">
          {back("Change flights", newSearch)}
          <h2>Travellers & seats</h2>
          <p>Enter passenger names and select a seat on each flight.</p>
          <form onSubmit={hold} className="grid">
            <div>
              <section className="card">
                <h3>
                  <UserRound />
                  Traveller details
                </h3>
                {travellers.map((p, i) => (
                  <div className="person" key={i}>
                    <label>
                      Passenger {i + 1}
                      <input
                        required
                        minLength={2}
                        maxLength={70}
                        placeholder="Full name"
                        value={p.name}
                        onFocus={() => focusOn(i)}
                        onChange={(e) => update(i, { name: e.target.value })}
                      />
                    </label>
                    <label>
                      Extra baggage
                      <select value={p.bags} onChange={(e) => update(i, { bags: +e.target.value })}>
                        <option value="0">15 kg included</option>
                        <option value="5">+5 kg · ₹550 / flight</option>
                        <option value="10">+10 kg · ₹1,100 / flight</option>
                      </select>
                    </label>
                  </div>
                ))}
              </section>
              <section className="card">
                <div className="row">
                  <h3>
                    <Armchair />
                    Choose seats
                  </h3>
                  <button
                    type="button"
                    title="Refresh inventory"
                    onClick={() =>
                      work(async () => {
                        const fs = await Promise.all(chosen.map((f) => api<Flight>("flights/" + f.id)));
                        choose(fs);
                        people(
                          travellers.map((p) => ({
                            ...p,
                            seats: p.seats.map((s, i) => (fs[i].taken.includes(s) ? "" : s)),
                          })),
                        );
                        key.current = crypto.randomUUID();
                      })
                    }
                  >
                    <RefreshCw size={16} />
                    Refresh
                  </button>
                </div>
                <div className="tabs">
                  {chosen.map((f, i) => (
                    <button
                      type="button"
                      className={i === leg ? "on" : ""}
                      key={i}
                      onClick={() => {
                        L(i);
                        focusOn(0);
                      }}
                    >
                      {names[i]} · {f.number}
                    </button>
                  ))}
                </div>
                <div className="pills">
                  {travellers.map((p, i) => (
                    <button
                      type="button"
                      className={focus === i ? "choose" : "outline"}
                      onClick={() => focusOn(i)}
                      key={i}
                    >
                      {p.name || "Passenger " + (i + 1)} · {p.seats[leg] || "—"}
                    </button>
                  ))}
                </div>
                <Cabin
                  flight={chosen[leg]}
                  travellers={travellers}
                  leg={leg}
                  focus={focus}
                  pickSeat={pickSeat}
                />
              </section>
            </div>
            <aside className="card">
              <h3>Fare summary</h3>
              {chosen.map((f, i) => (
                <div className="segment" key={i}>
                  <b>
                    {f.origin} → {f.destination} · {f.number}
                  </b>
                  <p>
                    {time(f.dep, f.origin, true)} · {time(f.dep, f.origin)}
                  </p>
                </div>
              ))}
              <div className="line">
                Base fare <b>{money(fares)}</b>
              </div>
              <div className="line">
                Seats & bags <b>{money(extras)}</b>
              </div>
              <button
                type="button"
                className="coupon"
                onClick={() => {
                  code(promo ? "" : "FLY10");
                  key.current = crypto.randomUUID();
                }}
              >
                {promo ? "Remove FLY10 · −" + money(discount) : "Apply FLY10 · Save 10%"}
              </button>
              <div className="row sum">
                Total <strong>{money(total)}</strong>
              </div>
              {chosen.length > 1 && leg === 0 ? (
                <button
                  type="button"
                  className="primary wide"
                  onClick={() => {
                    L(1);
                    focusOn(0);
                  }}
                >
                  Return seats <ArrowRight />
                </button>
              ) : (
                <button disabled={busy} className="primary wide">
                  Hold seats <ArrowRight />
                </button>
              )}
              <p className="caption">
                Holds last up to 10 minutes. Checkout closes 30 minutes before departure.
              </p>
            </aside>
          </form>
        </main>
      )}
      {page === "trips" && (
        <main className="wrap content">
          <div className="row">
            <h2>My trips</h2>
            <button className="outline" onClick={newSearch}>
              Book a flight <ArrowRight />
            </button>
          </div>
          <input
            className="lookup"
            placeholder="Find by PNR, airport or passenger"
            value={query}
            onChange={(e) => filter(e.target.value)}
          />
          {!trips.length && (
            <section className="card">
              No bookings yet. Your held and confirmed trips will appear here.
            </section>
          )}
          {trips
            .filter((b) =>
              (
                b.pnr +
                " " +
                b.tickets
                  .map((t) =>
                    [t.origin, t.destination, t.passenger, city(t.origin), city(t.destination)].join(" "),
                  )
                  .join(" ")
              )
                .toLowerCase()
                .includes(query.toLowerCase()),
            )
            .map((b) => {
              const t = b.tickets[0];
              return (
                <button className="card row journey" key={b.pnr} onClick={() => work(() => openTrip(b.pnr))}>
                  <div>
                    <small>PNR · {b.pnr}</small>
                    <h3>
                      {city(t.origin)} → {city(t.destination)}
                    </h3>
                    <p>
                      {time(t.dep, t.origin, true)} · {t.number_code} · {b.tickets.length} seat(s)
                    </p>
                  </div>
                  {status(b.state)}
                  <strong>{money(b.total)}</strong>
                  <ChevronRight />
                </button>
              );
            })}
        </main>
      )}
      {page === "detail" && trip && (
        <main className="wrap content detail">
          {back("My trips", () => work(myTrips))}
          <div className="row">
            <h2>{trip.state === "HELD" ? "Complete booking" : "Booking details"}</h2>
            <button onClick={() => work(() => openTrip(trip.pnr))}>
              <RefreshCw size={16} />
              Refresh
            </button>
          </div>
          {info && <div className="success">{info}</div>}
          <div className="grid">
            <div>
              <Passes trip={trip} time={time} />
              <section className="card events">
                <h3>
                  <Clock3 />
                  Booking history
                </h3>
                {trip.events.map((e, i) => (
                  <div className="line" key={i}>
                    {e.description}
                    <p>{new Date(e.created * 1000).toLocaleString()}</p>
                  </div>
                ))}
              </section>
            </div>
            <aside className="card">
              <div className="row">
                <b>PNR · {trip.pnr}</b>
                {status(trip.state === "HELD" && !seconds ? "EXPIRED" : trip.state)}
              </div>
              {trip.discount > 0 && (
                <div className="line">
                  FLY10 savings <b>{money(trip.discount)}</b>
                </div>
              )}
              <div className="row sum">
                Total <strong>{money(trip.total)}</strong>
              </div>
              {trip.payments.map((p) => (
                <div key={p.kind} className="line">
                  {p.kind}
                  <b>{money(p.amount)}</b>
                </div>
              ))}
              {trip.state === "HELD" && seconds > 0 && (
                <>
                  <h3>
                    <Clock3 />
                    Hold ends in {Math.floor(seconds / 60)}:{String(seconds % 60).padStart(2, "0")}
                  </h3>
                  <p>Simulated payment. No real money or card details are involved.</p>
                  <button disabled={busy} className="primary wide" onClick={() => action("pay")}>
                    Pay {money(trip.total)} <ArrowRight />
                  </button>
                  <button disabled={busy} className="outline wide" onClick={() => action("decline")}>
                    Simulate decline
                  </button>
                </>
              )}
              {trip.state === "CONFIRMED" && (
                <>
                  {trip.tickets.some(
                    (t) => !t.checked_in && t.dep > trip.now + 1800 && t.dep <= trip.now + 172800,
                  ) && (
                    <>
                      <button disabled={busy} className="primary wide" onClick={() => action("checkin")}>
                        <Check />
                        Check in
                      </button>
                      <p>Available from 48 hours until 30 minutes before each flight.</p>
                    </>
                  )}
                  {trip.tickets.some((t) => !t.checked_in && t.dep > trip.now + 172800) && (
                    <p>Check-in opens 48 hours before each remaining flight.</p>
                  )}
                  <button className="outline wide" onClick={() => window.print()}>
                    <Printer />
                    Print / Save PDF
                  </button>
                </>
              )}
              {((trip.state === "HELD" && seconds > 0) || trip.state === "CONFIRMED") && (
                <button className="danger wide" disabled={busy} onClick={() => action("cancel")}>
                  Cancel booking
                </button>
              )}
              <button className="wide" onClick={newSearch}>
                Search flights
              </button>
            </aside>
          </div>
        </main>
      )}
      {page === "ops" && ops && (
        <main className="wrap content">
          <h2>Flight operations</h2>
          {info && <div className="success">{info}</div>}
          <div className="metrics">
            {[
              ["Confirmed bookings", ops.confirmed],
              ["Active holds", ops.held],
              ["Net sales", money(ops.sales)],
              ["Refunds", money(ops.refunds)],
            ].map(([label, value]) => (
              <section key={label} className="card">
                <p>{label}</p>
                <h2>{value}</h2>
              </section>
            ))}
          </div>
          <form
            className="fields card"
            onSubmit={(e) => {
              e.preventDefault();
              work(operations);
            }}
          >
            {controls}
            <button className="primary">Load flights</button>
          </form>
          <Schedule
            from={from}
            to={to}
            day={day}
            busy={busy}
            work={work}
            onRefresh={async () => {
              await operations();
              invalidate();
              tell("Flight scheduled.");
            }}
          />
          {manifest.map((f) => (
            <section className="card row ops" key={f.id}>
              <b>
                {f.number} · {time(f.dep, f.origin)}
              </b>
              {status(f.state)}
              <p>{f.taken.length} / 48 allocated</p>
              <button className="outline" onClick={() => operate(f.id, "delay")}>
                Delay 30 min
              </button>
              <button className="danger" onClick={() => operate(f.id, "cancel")}>
                Cancel flight
              </button>
            </section>
          ))}
          <div className="grid">
            <section className="card">
              <h3>Latest activity</h3>
              {ops.activity.map((a, i) => (
                <div className="line" key={i}>
                  {a.description}
                  <p>
                    {a.pnr} · {new Date(a.created * 1000).toLocaleString()}
                  </p>
                </div>
              ))}
            </section>
            <section className="card">
              <h3>Seats sold by route</h3>
              {ops.routes.map((r, i) => (
                <div key={i} className="line">
                  {r.origin} → {r.destination}
                  <b>{r.sold}</b>
                </div>
              ))}
            </section>
          </div>
        </main>
      )}
      <footer className="wrap row">
        <span>AeroNexus · Simulation only</span>
        <span>INR · All flight times local</span>
      </footer>
      {modal && (
        <div className="veil">
          <form className="card modal" role="dialog" onSubmit={login}>
            <div className="row">
              {logo}
              <button
                type="button"
                aria-label="Close"
                onClick={() => {
                  auth("");
                  err("");
                  choose([]);
                  setIntent(null);
                }}
              >
                <X />
              </button>
            </div>
            <h2>{modal === "login" ? "Welcome back" : "Create an account"}</h2>
            <p>Use fictional details for this local booking demo.</p>
            {alert}
            {modal === "register" && (
              <label>
                Full name
                <input name="name" autoComplete="name" minLength={2} required />
              </label>
            )}
            <label>
              Email
              <input type="email" name="email" autoComplete="username" required />
            </label>
            <label>
              Password
              <input
                type="password"
                minLength={10}
                name="password"
                placeholder="At least 10 characters"
                autoComplete={modal === "login" ? "current-password" : "new-password"}
                required
              />
            </label>
            <button className="primary wide" disabled={busy}>
              {modal === "login" ? "Sign in" : "Register"} <ArrowRight />
            </button>
            <button
              className="wide"
              type="button"
              onClick={() => {
                auth(modal === "login" ? "register" : "login");
                err("");
              }}
            >
              {modal === "login" ? "Create an account" : "Already registered? Sign in"}
            </button>
          </form>
        </div>
      )}
    </>
  );
}
createRoot(document.getElementById("root")!).render(<App />);
