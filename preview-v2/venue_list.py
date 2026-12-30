from pathlib import Path
import json,hashlib
def generate(root,out):
    data=json.loads((root/'manifest.json').read_text())
    names={'EPL':'Premier League','LaLiga':'La Liga','SerieA':'Serie A','Ligue1':'Ligue 1','UCL':'Champions League'}
    other={'Manchester United':['Man Utd','Man United','Man U','Manchester Utd'],'Manchester City':['Man City'],'Brighton & Hove Albion':['Brighton'],'Tottenham Hotspur':['Spurs','Tottenham'],'Nottingham Forest':['Nottm Forest'],'Paris Saint-Germain':['PSG','Paris SG'],'Inter Milan':['Internazionale','Inter'],'AC Milan':['Milan'],'Barcelona':['Barça'],'Atlético Madrid':['Atletico de Madrid','Atleti'],'Real Sociedad':['Sociedad'],'Athletic Bilbao':['Athletic Club'],'Deportivo A Coruña':['Deportivo'],'Toronto Maple Leafs':['Leafs'],'Montreal Canadiens':['Habs'],'Philadelphia 76ers':['Sixers'],'Los Angeles Lakers':['LA Lakers'],'Los Angeles Clippers':['LA Clippers'],'Los Angeles Rams':['LA Rams'],'Los Angeles Kings':['LA Kings'],'New York Rangers':['NY Rangers'],'New York Jets':['NY Jets'],'New York Giants':['NY Giants'],'New York Knicks':['NY Knicks']}
    lines=['package net.streamnova.tv;','final class VenueList { static void install(){']
    for a in data['assets']:
        path=a['asset']
        assert hashlib.sha256((root/path).read_bytes()).hexdigest()==a['sha256']
        group=a['competition']
        team=a['team'] or 'shared'
        aliases=other.get(team,[])[:]
        if group in ['NFL','NHL','NBA']:
            aliases.append(team.split()[-1])
        elif team.endswith((' United',' City',' Town')) and not team.startswith('Manchester'):aliases.append(team.rsplit(' ',1)[0])
        credit=team if a['team'] else data['competitions'][group]
        credit+='  •  '+a['credit']+'  •  '+(a['license'] or 'StreamNova')
        if a["source"]:credit+="  |  "+a["work"]+"  |  "+a["source"]+("  |  "+a["licenseUrl"] if a["licenseUrl"] else "")
        args=[names.get(group,group),path,a['sha256'],credit,team]+aliases
        lines.append("VenueMap.add("+','.join(json.dumps(s,ensure_ascii=False) for s in args)+");")
    assert len(lines)==176
    (out/'VenueList.java').write_text('\n'.join(lines+['}}']))
