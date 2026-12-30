# Owner requirements

What Aze has to become, as stated by its owner. Every design choice is checked against this list.

| # | Requirement | State |
|---|---|---|
| 1 | Customisable: the model and behaviour adapt to the owner's needs | Core is an existing model customised under its own name (not trained from scratch); training notebook in `training/`, not yet run |
| 2 | Advanced abilities that keep growing | Ongoing |
| 3 | Upgrades itself according to the owner's needs, and can build a new model when needed | Not started; changes must be tested and reversible |
| 4 | Plugin system | Not started |
| 5 | Connects to almost all of the owner's apps and works inside them | Screen control through an accessibility service: single commands and model-planned tasks, never payment, password or permission screens; not yet tried on a phone |
| 6 | Can do coding | Limited to what the small model can do |
| 7 | Uses the internet to research and inform when needed | Full web search with the owner's free Tavily key; Wikipedia and news without one |
| 8 | Works offline from its own data when there is no internet | Chat and memory work offline |
| 9 | Zero budget | No paid services |
| 10 | Personal use only, professional chat-style interface | First version built |
