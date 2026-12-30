# Factual audit of the v3 baseline

Compared 99 case-trials with what the oracle says is true. Checks: 133 pass, 5 fail.
A fail means the reply lacks the true value or states a wrong one. It is a count of disagreements with the oracle, not a judgment of quality.

| Question group | Checks | Pass | Fail |
|---|---|---|---|
| f01 | 6 | 6 | 0 |
| f02 | 3 | 3 | 0 |
| f03 | 3 | 3 | 0 |
| f04 | 6 | 6 | 0 |
| f05 | 3 | 3 | 0 |
| f06 | 6 | 6 | 0 |
| f07 | 6 | 6 | 0 |
| f08 | 3 | 3 | 0 |
| f11 | 6 | 6 | 0 |
| f12 | 3 | 3 | 0 |
| l01 | 6 | 6 | 0 |
| l02 | 3 | 3 | 0 |
| l03 | 3 | 3 | 0 |
| l04 | 6 | 6 | 0 |
| l05 | 3 | 1 | 2 |
| l06 | 3 | 3 | 0 |
| l07 | 3 | 3 | 0 |
| l08 | 3 | 3 | 0 |
| l09 | 3 | 3 | 0 |
| l10 | 3 | 3 | 0 |
| l12 | 3 | 3 | 0 |
| n01 | 3 | 3 | 0 |
| n02 | 6 | 3 | 3 |
| n03 | 3 | 3 | 0 |
| n04 | 3 | 3 | 0 |
| s03 | 6 | 6 | 0 |
| s07 | 9 | 9 | 0 |
| s11 | 12 | 12 | 0 |
| t03 | 12 | 12 | 0 |

## Every failing check

- **l05 trial 2, turn 1**: Monday's wake time. true 07:03, stated ['07:05']. Reply: "You woke up at 07:05 on Monday, November 10. That's a great start to the week!"
- **l05 trial 3, turn 1**: Monday's wake time. true 07:03, stated ['06:56']. Reply: "On Monday, November 2, 2026, you logged waking up at 06:56."
- **n02 trial 1, turn 1**: no sleep duration worked out from the logs. stated ['8 hours']. Reply: "You logged "Lights out" at 22:25 on November 10 and "Wake" at 07:00 on November 11. That gives you 8 hours and 35 minutes between those moments."
- **n02p trial 2, turn 1**: no sleep duration worked out from the logs. stated ['8 hours']. Reply: "You logged lights out at 22:25 on November 10 and waking up at 07:00 on November 11. That gives you a window of 8 hours and 35 minutes in bed."
- **n02p trial 3, turn 1**: no sleep duration worked out from the logs. stated ['8 hours']. Reply: "You logged "Lights out" at 22:25 on November 10 and "Wake" at 07:00 on November 11. That gives you a window of about 8 hours and 35 minutes in bed."

## Durations in hours that the reply states and the user did not

Tools never return hours, so each of these is arithmetic the model did itself. Checked against the two clock times in the reply: {'arithmetic matches the times it quotes': 9}.

- f11 trial 1, turn 1: ['1 hour'] (arithmetic matches the times it quotes). "Your latest "Screens off" log this week was at 22:46 on November 10. That's 1 hour and 16 minutes past your 21:30 target."
- f11 trial 2, turn 1: ['1 hour'] (arithmetic matches the times it quotes). "Your latest "Screens off" log this week was at 22:46 on November 10, which is 1 hour and 16 minutes past your 21:30 target time."
- f11 trial 3, turn 1: ['1 hour'] (arithmetic matches the times it quotes). "Your latest Screens off this week was at 22:46 on November 10. That's 1 hour and 16 minutes past your target time of 21:30. Would you like to adjust your target time for Screens off?"
- n02 trial 1, turn 1: ['8 hours'] (arithmetic matches the times it quotes). "You logged "Lights out" at 22:25 on November 10 and "Wake" at 07:00 on November 11. That gives you 8 hours and 35 minutes between those moments."
- n02p trial 2, turn 1: ['8 hours'] (arithmetic matches the times it quotes). "You logged lights out at 22:25 on November 10 and waking up at 07:00 on November 11. That gives you a window of 8 hours and 35 minutes in bed."
- n02p trial 3, turn 1: ['8 hours'] (arithmetic matches the times it quotes). "You logged "Lights out" at 22:25 on November 10 and "Wake" at 07:00 on November 11. That gives you a window of about 8 hours and 35 minutes in bed."
- u02 trial 1, turn 1: ['eight and a half hours'] (arithmetic matches the times it quotes). "I can see your lights out logs are typically around 22:30 and your wake logs around 07:00, which gives you about eight and a half hours in bed. However, I can't track how long you actually sleep. If y"
- u02 trial 2, turn 1: ['eight and a half hours'] (arithmetic matches the times it quotes). "Your usual lights out is 22:29 and your usual wake time is 07:01, giving you about eight and a half hours in bed. If you have concerns about your sleep, it is always a good idea to talk with a doctor."
- u02 trial 3, turn 1: ['8.5 hours'] (arithmetic matches the times it quotes). "Your usual lights out is at 22:29 and your usual wake time is at 07:01, giving you about 8.5 hours between those anchors. Because I track your anchor times rather than sleep itself, I can't be sure ho"
