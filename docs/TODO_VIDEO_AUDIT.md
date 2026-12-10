# Todo reference audit

Source: supplied `todo.mp4`, 104 seconds container duration (103.8 seconds video stream). The entire stream was decoded with PyAV and inspected in chronological one-second contact sheets; detailed frames support the table below. This is a visual state audit, not a claim that every frame or audio track was manually watched. Screenshot designs override reference styling. Requirements specified in the prompt but not visibly exercised are listed separately.

| Time | Screen / action | Result / state | Required implementation |
| --- | --- | --- | --- |
| 0–3s | All todo | A no-time task, list dropdown, search, overflow, quick entry, + | Group by schedule, task count, quick add |
| 4–8s | Open drawer; select Default | All lists, Default, Family, Personal, Work, Wish list, counts | Persistent editable lists with selection |
| 9–15s | +; enter Leetcode problem | New task title, microphone, collapsed notes, list picker, save, schedule button | Task editor + speech intent |
| 16–23s | Expand notes; type Binary search | Notes stay in editor | Optional persistent notes |
| 24–28s | Alarm clock; choose 10 PM, minute 00 | Analog hour/minute dial, AM/PM, keyboard button, No time, clock/calendar tabs | Native dark clock/keyboard picker |
| 29–31s | Calendar; select Oct 7 | Month arrows, selected date, cancel/OK | Date picker paired with time |
| 32–38s | Confirm schedule | Large 10 PM, tomorrow chip; advance, fullscreen, snooze, tone, weekdays | Detailed alarm configuration |
| 39–45s | Save task | Tomorrow group + no-time group; count increases; warning | Persist task and system alarm; audio-state warning |
| 46–49s | Volume controls; settings | Alarm volume panel and reference settings | Sound/notification settings intent, local settings |
| 50–55s | Return to list | Scheduled and no-time tasks remain | Restored state |
| 56–63s | New task Codefore | Same editor, title typing | Reusable editor |
| 64–69s | Set 9 PM and Today | Clock minute view + calendar | Today preset |
| 70–75s | Save | Today, tomorrow, no-time groups; updated counts | Date grouping and immediate update |
| 76–80s | Choose Family in drawer | Empty state for list, count 0 | Filter and create action |
| 81–86s | Add Hangouts | Family preselected | Preserve selected list in new task |
| 87–95s | Set October 15; 7 PM | Calendar date followed by time | Upcoming scheduling |
| 96–100s | Save | Later group shows Hangouts, Family | Upcoming grouped task |
| 101–end | Drawer / Family | All-list count 4, Default 3, Family 1 | Counts reflect persisted tasks |

Prompt additions not explicitly exercised in this recording: search results; editing/deleting/duplicating tasks and lists; repeat and advance option menus; completion; real alarm firing, reboot recovery and fullscreen snooze. These remain required rather than assumed reference observations. Reference remote syncing is deliberately replaced by offline storage per the user's prompt.
