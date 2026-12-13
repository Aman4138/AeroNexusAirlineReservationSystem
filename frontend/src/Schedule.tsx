import { FormEvent } from "react";
import { CalendarDays } from "lucide-react";
import { api, Flight } from "./api";

export function Schedule({
  from,
  to,
  day,
  onRefresh,
  busy,
  work,
}: {
  from: string;
  to: string;
  day: string;
  onRefresh: () => Promise<void>;
  busy: boolean;
  work: (job: () => Promise<void>) => Promise<void>;
}) {
  function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const form = event.currentTarget,
      fields = Object.fromEntries(new FormData(form));
    work(async () => {
      await api<Flight>("ops/flights", {
        number: String(fields.number).toUpperCase(),
        origin: from,
        destination: to,
        departure: day + "T" + fields.time,
        minutes: Number(fields.duration),
        fare: Number(fields.fare),
        gate: String(fields.gate).toUpperCase(),
      });
      form.reset();
      await onRefresh();
    });
  }
  return (
    <details className="card">
      <summary>
        <CalendarDays size={18} />
        Schedule a flight
      </summary>
      <p>
        Use the route and departure date above. Time is local to {from}. New flights use the standard 48-seat
        cabin.
      </p>
      <form className="schedule" onSubmit={submit}>
        <label>
          Number
          <input name="number" placeholder="AN1001" pattern="[Aa][Nn][0-9]{4}" required />
        </label>
        <label>
          Local time
          <input name="time" type="time" required />
        </label>
        <label>
          Duration (min)
          <input name="duration" type="number" min={45} max={600} defaultValue="125" required />
        </label>
        <label>
          Fare (₹)
          <input name="fare" type="number" min={500} max={150000} defaultValue={3800} required />
        </label>
        <label>
          Gate
          <input name="gate" placeholder="B5" pattern="[a-zA-Z][0-9]{1,2}" required />
        </label>
        <button className="primary" disabled={busy}>
          Schedule {from} → {to}
        </button>
      </form>
    </details>
  );
}
