import matplotlib; matplotlib.use("Agg")
import matplotlib.pyplot as plt, matplotlib.dates as md
from matplotlib.patches import Patch
from matplotlib.lines import Line2D
from datetime import date, timedelta as td
D=lambda s: date.fromisoformat("2026-"+s)
rows=[ # (label, start, end, status) status: done/progress/planned/phase/milestone
("Phase I: Concept",None,None,"phase"),
("Game concept and brainstorming","09-01","09-14","done"),
("Phase I writeup","09-14","09-20","done"),
("Phase I submission","09-20",None,"ms"),
("Phase II: Design and software",None,None,"phase"),
("Rules and mechanics redesign","09-21","10-14","done"),
("Hardware selection and component request","10-12","10-16","done"),
("Circuit and build planning","10-13","10-16","done"),
("Cornucopia and zone station firmware","10-13","10-16","done"),
("Java controller (patterns, threads, dashboard)","10-15","10-17","done"),
("Class diagram and Phase II report","10-17","10-18","progress"),
("Phase II submission","10-18",None,"ms"),
("Phase III: Build, integrate, deliver",None,None,"phase"),
("Receive components, configure XBees","10-19","10-28","planned"),
("XBeeLink (Java ZigBee coordinator)","10-24","11-02","planned"),
("Cornucopia node build and test","10-25","11-01","planned"),
("Cave and River stations build and test","10-28","11-04","planned"),
("Armband firmware and hardware","10-27","11-10","planned"),
("Weapon props and trigger cables","11-03","11-10","planned"),
("Full system integration","11-08","11-15","planned"),
("Playtesting and balancing","11-13","11-18","planned"),
("Final report, video, GitHub repo","11-14","11-22","planned"),
("Phase III submission","11-22",None,"ms"),
]
C={"done":"#2F5D8A","progress":"#6E9BC5","planned":"#C9D9EA"}
INK="#222222"; MUTED="#666666"
fig,ax=plt.subplots(figsize=(12,7.6),dpi=200)
n=len(rows)
for i,(lab,s,e,st) in enumerate(rows):
    y=n-1-i
    if st=="phase":
        ax.axhspan(y-0.5,y+0.5,color="#EFEFEF",zorder=0)
        continue
    if st=="ms":
        ax.plot(md.date2num(D(s)),y,marker="D",ms=9,color=INK,zorder=3)
        ax.annotate(D(s).strftime("%d %b"),(md.date2num(D(s)),y),xytext=(9,0),textcoords="offset points",va="center",fontsize=8.5,color=MUTED)
        continue
    a=md.date2num(D(s)); b=md.date2num(D(e)+td(days=1))
    ax.barh(y,b-a,left=a,height=0.56,color=C[st],edgecolor="white",linewidth=1.5,zorder=2)
labels=[r[0] for r in rows]
ax.set_yticks(range(n)); ax.set_yticklabels(labels[::-1],fontsize=9.5,color=INK)
for t,r in zip(ax.get_yticklabels(),rows[::-1]):
    if r[3]=="phase": t.set_fontweight("bold")
    if r[3]=="ms": t.set_style("italic"); t.set_color(MUTED)
ax.set_ylim(-0.6,n-0.4)
ax.set_xlim(md.date2num(date(2026,8,31)),md.date2num(date(2026,11,25)))
ax.xaxis.set_major_locator(md.WeekdayLocator(byweekday=md.MO))
ax.xaxis.set_major_formatter(md.DateFormatter("%d %b"))
ax.tick_params(axis="x",labelsize=8.5,colors=MUTED); ax.tick_params(axis="y",length=0)
ax.xaxis.tick_top()
ax.grid(axis="x",color="#E3E3E3",linewidth=0.8,zorder=0)
for sp in ax.spines.values(): sp.set_visible(False)
today=md.date2num(date(2026,10,18))
ax.axvline(today,color="#C0392B",linewidth=1.5,linestyle="--",zorder=4)
ax.text(today,-1.05,"Today (18 Oct)",color="#C0392B",fontsize=8.5,ha="center",va="top")
ax.set_title("Tribute: project schedule",loc="left",fontsize=14,fontweight="bold",color=INK,pad=28)
leg=[Patch(color=C["done"],label="Completed"),Patch(color=C["progress"],label="In progress"),
     Patch(color=C["planned"],label="Planned"),Line2D([],[],marker="D",ls="",color=INK,label="Deadline")]
ax.legend(handles=leg,loc="lower left",bbox_to_anchor=(0,-0.13),ncol=4,frameon=False,fontsize=9)
plt.tight_layout()
plt.savefig("tribute-gantt.png",bbox_inches="tight"); plt.savefig("tribute-gantt.svg",bbox_inches="tight")
