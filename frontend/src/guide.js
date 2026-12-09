/** Plain-language descriptions of every section, shown as tooltips, in the welcome card and on the Help page. */
export const SECTIONS = {
  STUDENT: [
    ["/dashboard", "Dashboard", "Your home page: repairs in progress, ones waiting for your confirmation, and campus notices."],
    ["/requests/new", "Create Request", "Report something broken: choose a category, describe it, add a photo and pick a time for the specialist to come."],
    ["/requests", "My Requests", "All your reports with their current status. Open one to follow progress, write comments and confirm the repair."],
    ["/notifications", "Notifications", "Every change to your requests (a worker is booked, work started, repair finished) and notices from the dormitory office."],
    ["/chat", "Chat", "Two kinds of chat: the chat of your block, open to its residents, and a private conversation with the dormitory office."],
    ["/profile", "Profile", "Your phone number and password. Your room is added to new requests automatically; to move, send a room change request here."],
  ],
  WORKER: [
    ["/dashboard", "Dashboard", "Today's visits, urgent tasks and your recent results."],
    ["/tasks", "Assigned Tasks", "Everything assigned to you. Start a task when you arrive and mark it completed with a short summary and a photo."],
    ["/notifications", "Notifications", "New assignments, changed visit times and cancelled visits."],
    ["/chat", "Block Chats", "One chat for each dormitory block, shared with its residents and the dormitory office."],
    ["/profile", "Profile", "Your details and password."],
  ],
  ADMIN: [
    ["/dashboard", "Dashboard", "Campus overview: key numbers, urgent reports, requests that still need a worker, and the form for campus notices."],
    ["/requests", "All Requests", "Every request on campus. Search and filter, assign a worker, change priority or status, and clean up finished requests."],
    ["/incidents", "Incidents", "Group reports that share one cause (for example a Wi‑Fi outage) and close them all at once."],
    ["/workers", "Workers & Schedule", "Who is on the team, their booked visits for the week, ratings, and worker accounts."],
    ["/students", "Students", "Resident directory with request history; export to CSV."],
    ["/statistics", "Statistics", "Requests per day, resolution rate, repair time and worker performance; export to CSV."],
    ["/moderation", "Chat moderation", "Messages that were blocked for obscene or offensive language. Tick entries to delete them, or clear the whole log."],
    ["/notifications", "Notifications", "New reports, comments and ratings."],
    ["/chat", "Chat", "Answer students' private messages and watch the chat of every block. “Clean up” lets you delete chosen messages or empty a chat."],
  ],
};

export const STEPS = {
  STUDENT: [
    ["1", "Report it", "Press Create Request, choose what is broken and when the specialist may come."],
    ["2", "Follow it", "My Requests shows the status: New, Assigned, In Progress, Completed. You get a notification at every step."],
    ["3", "Confirm it", "When the repair is done, check it and confirm with a rating. Not fixed? Say so and it goes back to the worker."],
  ],
  WORKER: [
    ["1", "See your tasks", "Assigned Tasks lists your visits with the room, the problem and the time."],
    ["2", "Do the repair", "Press “Start work” when you begin. Comments and photos keep the student informed."],
    ["3", "Report the result", "Mark the task completed with a short summary. The student then confirms it."],
  ],
  ADMIN: [
    ["1", "Assign", "New reports appear on the Dashboard and in All Requests. Give each one to the right worker."],
    ["2", "Watch", "Urgent reports are highlighted. Group reports with one cause into an Incident."],
    ["3", "Close and clean up", "Finished repairs are confirmed by students. Delete old finished requests when you no longer need them."],
  ],
};

export const STATUSES = [
  ["New", "Reported, waiting for a worker."],
  ["Assigned", "A worker and a visit time are booked."],
  ["In Progress", "The worker has started."],
  ["Completed", "The worker says it is done. The student must check it."],
  ["Confirmed", "The student confirmed the repair. Finished."],
];

export const PRIORITY_HINT = {
  LOW: "Can wait: it does not stop you living in the room (a loose shelf, a scratch).",
  MEDIUM: "Needs fixing soon, but you can manage meanwhile (a dripping tap, a flickering lamp).",
  HIGH: "Seriously affects daily life (no heating, no hot water, no internet).",
  URGENT: "Danger or damage is growing (a leak, sparking socket). For gas or fire call campus security first.",
};
