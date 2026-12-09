/**
 * The controls for removing messages: delete the ticked ones, or everything. Both ask first, because it cannot be undone.
 * `noun` names what is deleted ("messages"), `where` says which chat ("the chat of block A").
 */
export default function ClearBar({ selected, onSelectedClear, onDeleteSelected, onDeleteAll, noun = "messages", where = "", busy = false }) {
  const n = selected.size;
  const deleteSelected = () => {
    if (window.confirm(`Delete ${n} selected ${n === 1 ? noun.replace(/s$/, "") : noun}${where ? ` from ${where}` : ""}? This cannot be undone.`)) onDeleteSelected();
  };
  const deleteAll = () => {
    if (window.confirm(`Delete ALL ${noun}${where ? ` of ${where}` : ""}? Everyone loses them and this cannot be undone.`)) onDeleteAll();
  };
  return (
    <div className="clearbar" role="group" aria-label="Clean up">
      <span>{n ? `${n} selected` : "Tick messages to delete them"}</span>
      <span className="clearbtns">
        {n > 0 && <button type="button" className="btn sec sm" onClick={onSelectedClear}>Clear selection</button>}
        <button type="button" className="btn sm danger" disabled={busy || n === 0} onClick={deleteSelected}>Delete selected</button>
        <button type="button" className="btn sm danger" disabled={busy} onClick={deleteAll}>Delete all…</button>
      </span>
    </div>
  );
}
