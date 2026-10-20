import { useState } from "react";
import { useNavigate } from "react-router-dom";
import Icon from "../../components/Icon.jsx";
import { Chips, Empty, ErrorBox, Loading, PageHead, RequestTable } from "../../components/ui.jsx";
import { useApi } from "../../hooks.js";
import { ACTIVE } from "../../constants.js";

const FILTERS = { all: "All", active: "Active", COMPLETED: "Awaiting review", CONFIRMED: "Confirmed" };

export default function MyRequests() {
  const navigate = useNavigate();
  const { data, error, loading } = useApi("/requests", { interval: 30000 });
  const [filter, setFilter] = useState("all");

  if (loading) return <Loading />;
  const list = (data || []).filter((r) =>
    filter === "all" ? true : filter === "active" ? ACTIVE.includes(r.status) : r.status === filter);
  const create = <button className="btn" onClick={() => navigate("/requests/new")}><Icon name="plus" />Create Request</button>;

  return (
    <>
      <PageHead title="My Requests" sub="Every request you've reported, with its latest status." action={create} />
      <ErrorBox error={error} />
      <div className="card">
        <h3>Your requests</h3>
        <p className="cs">{data?.length || 0} total</p>
        <Chips options={FILTERS} value={filter} onChange={setFilter} />
        {data?.length ? <RequestTable requests={list} />
          : <Empty title="No requests yet" action={create}>When something breaks, report it here and book a time.</Empty>}
      </div>
    </>
  );
}
