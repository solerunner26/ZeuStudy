"""Builds studio/samples/monuments-of-india.pdf, the sample concept PDF used by the weekly-pack demo.

Written for ZeuStudy by extending the project's own five "History, art and culture" lessons, so it has no third-party
text. It is a stand-in until the owner supplies a real concept PDF. Facts still need an independent human review.
"""
from pathlib import Path
import fitz

PAGES = [
("1. Four anchors on the map", [
 "Before learning many monuments, fix four of them on the map: one in the north, one in the west, one in the south and one in the east.",
 "Taj Mahal. The Taj Mahal stands in Agra, Uttar Pradesh. The Mughal emperor Shah Jahan built it in memory of his wife Mumtaz Mahal. It is a white marble mausoleum on the bank of the Yamuna. Work began about 1632. It joined the UNESCO World Heritage List in 1983.",
 "Gateway of India. The Gateway of India stands on the seafront of Mumbai, Maharashtra. It is an arch built to mark the visit of King George V and Queen Mary in 1911. It was completed in 1924. The last British troops to leave independent India passed through it in 1948.",
 "Charminar. The Charminar stands in Hyderabad, Telangana. Muhammad Quli Qutb Shah built it in 1591. Its name means four minarets, one at each corner.",
 "Victoria Memorial. The Victoria Memorial stands in Kolkata, West Bengal. It is a white marble hall built in memory of Queen Victoria. Lord Curzon proposed it, and it opened in 1921. It is now a museum.",
 "Two white marble buildings are easy to mix up. The Taj Mahal is a tomb in Agra. The Victoria Memorial is a museum in Kolkata."]),
("2. Delhi and Agra: forts, a tower and a garden tomb", [
 "Delhi and Agra were capitals for many rulers, so their monuments are best learned in order of time.",
 "Qutub Minar. The Qutub Minar is a tall tapering tower at Mehrauli in Delhi. Qutb-ud-din Aibak began it about 1199 and Iltutmish added more storeys. It is 72.5 metres high. It joined the UNESCO World Heritage List in 1993.",
 "Agra Fort. Agra Fort is a red sandstone fort in Agra, Uttar Pradesh. Akbar began rebuilding it in 1565. Its walls enclose palaces and audience halls. It joined the UNESCO World Heritage List in 1983.",
 "Humayun's Tomb. Humayun's Tomb in Delhi was completed about 1570. It was the first great garden tomb on the Indian subcontinent, and it inspired later Mughal buildings such as the Taj Mahal. It joined the UNESCO World Heritage List in 1993.",
 "Red Fort. The Red Fort in Delhi was the palace fort of Shahjahanabad, the new capital of Shah Jahan. Work began in 1638. The Prime Minister raises the national flag here on Independence Day. It joined the UNESCO World Heritage List in 2007.",
 "Order of time: Qutub Minar, then Agra Fort, then Humayun's Tomb, then the Red Fort."]),
("3. On the trail of the Buddha", [
 "Four sites tell the Buddhist story: where the Buddha was enlightened, where he first taught, where an emperor honoured him and where monks studied.",
 "Bodh Gaya. Bodh Gaya is in Bihar. The Buddha attained enlightenment here. Its Mahabodhi Temple joined the UNESCO World Heritage List in 2002.",
 "Sarnath. Sarnath is near Varanasi in Uttar Pradesh. The Buddha gave his first sermon here. The Lion Capital of Ashoka found at Sarnath is the source of India's national emblem.",
 "Sanchi. Sanchi is in Madhya Pradesh, near Bhopal. Its Great Stupa was first commissioned by Ashoka in the 3rd century BCE. It is known for its carved stone gateways, called toranas. It joined the UNESCO World Heritage List in 1989.",
 "Nalanda. Nalanda is in Bihar. It was a great monastery and centre of learning that flourished from the 5th century CE. Scholars came from other parts of Asia to study here. It joined the UNESCO World Heritage List in 2016.",
 "A stupa is a solid dome that holds relics. People walk around it; they do not go inside."]),
("4. Temples and halls cut from living rock", [
 "A built temple grows upward, stone on stone. A rock-cut temple is the opposite: workers remove rock until the temple is left behind.",
 "Ajanta Caves. The Ajanta Caves are in Maharashtra. They are Buddhist caves famous for wall paintings of the Jataka tales. The oldest date from the 2nd century BCE. They joined the UNESCO World Heritage List in 1983.",
 "Ellora Caves. The Ellora Caves are in Maharashtra. Buddhist, Hindu and Jain caves stand side by side here. The Kailasa Temple at Ellora was carved from a single rock, from the top down, under the Rashtrakuta king Krishna I. Ellora joined the UNESCO World Heritage List in 1983.",
 "Elephanta Caves. The Elephanta Caves are on an island near Mumbai, Maharashtra. They are known for a huge three-headed sculpture of Shiva. They joined the UNESCO World Heritage List in 1987.",
 "Quick test: paintings point to Ajanta, three religions point to Ellora, and an island points to Elephanta."]),
("5. Stone builders of the south", [
 "Three southern kingdoms left three very different sites: a seashore, a tall temple tower and a ruined city.",
 "Mahabalipuram. Mahabalipuram is on the coast of Tamil Nadu. The Pallava kings built here in the 7th and 8th centuries. It is known for the Shore Temple and for rathas, temples shaped like chariots, each cut from a single rock. It joined the UNESCO World Heritage List in 1984.",
 "Brihadisvara Temple. The Brihadisvara Temple is in Thanjavur, Tamil Nadu. The Chola king Rajaraja I completed it about 1010. It is known for its very tall tower over the main shrine. It joined the UNESCO World Heritage List in 1987.",
 "Hampi. Hampi is in Karnataka, on the bank of the Tungabhadra. It was the capital of the Vijayanagara Empire. It is known for the stone chariot at the Vittala Temple. It joined the UNESCO World Heritage List in 1986.",
 "Be careful with the word chariot. Mahabalipuram has rathas, Hampi has a stone chariot shrine, and Konark in Odisha is a whole temple shaped as a chariot."]),
("6. Sun, sculpture and water", [
 "This page joins an eastern coast, a central plain and a western stepwell.",
 "Konark Sun Temple. The Konark Sun Temple is in Odisha. The Eastern Ganga king Narasimhadeva I built it in the 13th century. The temple is shaped as the chariot of the Sun god, with 24 carved wheels. It joined the UNESCO World Heritage List in 1984.",
 "Khajuraho Temples. The Khajuraho Temples are in Madhya Pradesh. The Chandela dynasty built them, mostly between 950 and 1050. They are known for fine sculpture on their outer walls. They joined the UNESCO World Heritage List in 1986.",
 "Rani ki Vav. Rani ki Vav is a stepwell at Patan in Gujarat. Queen Udayamati built it in the 11th century in memory of King Bhima I. It is designed like an upside-down temple going down to the water. It joined the UNESCO World Heritage List in 2014.",
 "Modhera Sun Temple. The Modhera Sun Temple is also in Gujarat. It was built in the 11th century in the reign of Bhima I. It has a large stepped tank in front of it.",
 "Two sun temples, two ends of India: Konark in the east and Modhera in the west."]),
("7. Rajasthan, and the whole map again", [
 "Rajasthan adds an observatory, a palace front and a hill fort. Then the whole map comes together.",
 "Jantar Mantar. The Jantar Mantar in Jaipur, Rajasthan, is a collection of large stone instruments for watching the sky. Sawai Jai Singh II completed it about 1734. It has a giant sundial. It joined the UNESCO World Heritage List in 2010.",
 "Hawa Mahal. The Hawa Mahal is in Jaipur, Rajasthan. Sawai Pratap Singh built it in 1799. Its front has 953 small windows that let the breeze through.",
 "Chittorgarh Fort. Chittorgarh Fort is in Rajasthan. Its Vijay Stambha, or Tower of Victory, was built by Rana Kumbha in the 15th century. It is one of the six Hill Forts of Rajasthan that joined the UNESCO World Heritage List in 2013.",
 "To revise a monument, ask three questions: Where is it? Who made it? What is the one thing nobody else has?"]),
("8. Approximate positions for the map activity", [
 "Positions are rounded to one decimal place. Latitude is degrees north, longitude is degrees east.",
 "Taj Mahal: 27.2 N, 78.0 E", "Gateway of India: 18.9 N, 72.8 E", "Charminar: 17.4 N, 78.5 E", "Victoria Memorial: 22.5 N, 88.3 E",
 "Bodh Gaya: 24.7 N, 85.0 E", "Sarnath: 25.4 N, 83.0 E", "Sanchi: 23.5 N, 77.7 E",
 "Ajanta Caves: 20.6 N, 75.7 E", "Ellora Caves: 20.0 N, 75.2 E", "Elephanta Caves: 19.0 N, 72.9 E",
 "Mahabalipuram: 12.6 N, 80.2 E", "Brihadisvara Temple: 10.8 N, 79.1 E", "Hampi: 15.3 N, 76.5 E",
 "Konark Sun Temple: 19.9 N, 86.1 E", "Khajuraho Temples: 24.9 N, 79.9 E", "Rani ki Vav: 23.9 N, 72.1 E",
 "Jantar Mantar: 26.9 N, 75.8 E", "Chittorgarh Fort: 24.9 N, 74.6 E"]),
]

out = Path(__file__).with_name("monuments-of-india.pdf")
doc = fitz.open()
toc = []
for n, (title, paras) in enumerate(PAGES, 1):
    page = doc.new_page(width=595, height=842)
    page.insert_text((56, 70), title, fontname="hebo", fontsize=18)
    y = 100
    for p in paras:
        size = 11.5
        h = 15.5 * (len(p) // 88 + 1) + 6
        left = page.insert_textbox(fitz.Rect(56, y, 539, y + h + 14), p, fontname="helv", fontsize=size, lineheight=1.3)
        assert left >= 0, (n, p[:30])
        y += h + 14 - left + 6
    page.insert_text((56, 810), f"Monuments of India: concept notes (ZeuStudy sample)   page {n}", fontname="helv", fontsize=8)
    toc.append([1, title, n])
doc.set_toc(toc)
doc.set_metadata({"title": "Monuments of India: concept notes", "author": "ZeuStudy"})
doc.save(out, garbage=4, deflate=True, no_new_id=True)
print(out.name, doc.page_count, "pages")
