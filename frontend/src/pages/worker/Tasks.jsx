import { useState } from "react";
import { Chips, ErrorBox, Loading, PageHead, RequestTable } from "../../components/ui.jsx";
import { useApi } from "../../hooks.js";

const FILTERS = { open: "Open", ASSIGNED: "Assigned", IN_PROGRESS: "In Progress", COMPLETED: "Completed", CONFIRMED: "Confirmed" };

export default function Tasks() {
  const { data, error, loading } = useApi("/requests", { interval: 30000 });
  const [filter, setFilter] = useState("open");

  if (loading) return <Loading />;
  const all = (data || []).slice().sort((a, b) =>
    `${a.visitDate || "9999"}${String(a.visitHour ?? 99).padStart(2, "0")}`.localeCompare(`${b.visitDate || "9999"}${String(b.visitHour ?? 99).padStart(2, "0")}`));
  const list = all.filter((r) => (filter === "open" ? r.status !== "CONFIRMED" : r.status === filter));

  return (
    <>
      <PageHead title="Assigned Tasks" sub="Your booked visits. Open a task to update its status." />
      <ErrorBox error={error} />
      <div className="card">
        <h3>Your task queue</h3>
        <p className="cs">{all.filter((r) => r.status !== "CONFIRMED").length} open</p>
        <Chips options={FILTERS} value={filter} onChange={setFilter} />
        <RequestTable requests={list} />
      </div>
    </>
  );
}
