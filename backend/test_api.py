import urllib.request,urllib.parse,json,concurrent.futures,time
BASE='http://127.0.0.1:8080/api/'
def call(path,data=None):
 req=urllib.request.Request(BASE+path,data=None if data is None else urllib.parse.urlencode(data).encode(),headers={} if data is None else {'Content-Type':'application/x-www-form-urlencoded'})
 try:
  with urllib.request.urlopen(req,timeout=15) as r:return r.status,json.load(r)
 except urllib.error.HTTPError as e:return e.code,json.load(e)
def ok(path,data=None):
 code,result=call(path,data)
 assert code==200,(path,code,result)
 return result
suffix=str(int(time.time()))
print('===== Create books and readers =====')
for i in range(3):
 ok('books',dict(isbn='TEST'+suffix+str(i),title=['Database System Concepts','Computer Networks','Operating System Concepts'][i],author=['Silberschatz','Tanenbaum','Silberschatz'][i],total_copies=[2,1,3][i]))
for no,name in [('DEMO001','演示读者甲'),('DEMO002','演示读者乙'),('DEMO003','演示读者丙')]:
 ok('readers',dict(student_no=no+'-'+suffix[-4:],name=name,phone=''))
books=ok('books')[-3:]
readers=ok('readers')[-3:]
book,one=books[0]['book_id'],books[1]['book_id']
r1,r2=readers[0]['reader_id'],readers[1]['reader_id']
print('===== Borrow return and repeated return =====')
loan=ok('borrow',dict(book_id=book,reader_id=r1))['loan_id']
ok('return',dict(loan_id=loan))
assert call('return',dict(loan_id=loan))[0]==409
print('PASS repeated return rejected')
print('===== Duplicate ISBN and invalid reader =====')
assert call('books',dict(isbn=books[0]['isbn'],title='duplicate',author='test',total_copies=1))[0]==409
assert call('borrow',dict(book_id=book,reader_id=99999999))[0]==409
print('PASS duplicate ISBN and invalid reader rejected')
print('===== Concurrent requests for the last copy =====')
def borrow(reader):return call('borrow',dict(book_id=one,reader_id=reader))[0]
with concurrent.futures.ThreadPoolExecutor(max_workers=2) as pool: codes=list(pool.map(borrow,[r1,r2]))
assert sorted(codes)==[200,409],codes
selected=[b for b in ok('books') if b['book_id']==one][0]
assert selected['available_copies']==0,selected
assert call('book-stock',dict(book_id=one,total_copies=0))[0]==409
print('PASS exactly one concurrent borrower obtained the last copy')
print('PASS invalid stock update rejected')
# Leave active loans for the demonstrated dashboard.
ok('borrow',dict(book_id=book,reader_id=readers[2]['reader_id']))
print('SUMMARY',json.dumps(ok('summary'),ensure_ascii=False))
print('All API checks passed.')

