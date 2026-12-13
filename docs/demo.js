(function(root){
 'use strict';
 const KEY='group8-library-demo-v1';
 const date=d=>new Intl.DateTimeFormat('sv-SE',{timeZone:'Asia/Shanghai',year:'numeric',month:'2-digit',day:'2-digit',hour:'2-digit',minute:'2-digit',second:'2-digit',hour12:false}).format(new Date(d));
 function seed(){
  const now=Date.now(),borrowed=date(now-86400000),due=date(now+13*86400000);
  return {books:[
   {book_id:1,isbn:'9787040406641',title:'数据库系统概论',author:'王珊、萨师煊',total_copies:3,available_copies:2},
   {book_id:2,isbn:'9787111213826',title:'数据库系统概念',author:'Silberschatz 等',total_copies:2,available_copies:1},
   {book_id:3,isbn:'9787115546081',title:'SQL 必知必会',author:'Ben Forta',total_copies:1,available_copies:1}],
   readers:[{reader_id:1,student_no:'DEMO001',name:'演示读者甲',phone:'',created_at:date(now)},{reader_id:2,student_no:'DEMO002',name:'演示读者乙',phone:'',created_at:date(now)},{reader_id:3,student_no:'DEMO003',name:'演示读者丙',phone:'',created_at:date(now)}],
   loans:[{loan_id:1,book_id:1,reader_id:1,borrowed_at:borrowed,due_at:due,returned_at:null},{loan_id:2,book_id:2,reader_id:2,borrowed_at:borrowed,due_at:due,returned_at:null}],
   logs:[],nextBook:4,nextReader:4,nextLoan:3,nextLog:1};
 }
 let memory;
 function load(){try{const s=root.localStorage.getItem(KEY);if(s)return JSON.parse(s);}catch(e){}return memory||(memory=seed());}
 function save(s){try{root.localStorage.setItem(KEY,JSON.stringify(s));}catch(e){}memory=s;}
 const copy=x=>JSON.parse(JSON.stringify(x));
 function required(f,k,max){const x=String(f[k]??'').trim();if(!x||x.length>max)throw Error('请输入有效的'+k+'（最多'+max+'字）');return x;}
 function integer(f,k,min=1){const s=String(f[k]??'');const n=Number(s);if(!s||!Number.isSafeInteger(n)||n<min)throw Error('请输入有效的整数：'+k);return n;}
 function assertState(s){for(const b of s.books){const active=s.loans.filter(l=>l.book_id===b.book_id&&!l.returned_at).length;if(b.available_copies<0||b.available_copies>b.total_copies||b.total_copies-b.available_copies!==active)throw Error('库存校验失败，请重置演示数据。');}}
 function dispatch(path,form){
  const s=copy(load()),[route,query='']=path.split('?'),f=form?(typeof form.entries==='function'?Object.fromEntries(form.entries()):form):null;
  if(!f){
   if(route==='books'){const q=(new URLSearchParams(query).get('q')||'').toLowerCase();return s.books.filter(b=>b.title.toLowerCase().includes(q)||b.isbn.toLowerCase().includes(q));}
   if(route==='readers')return s.readers;
   if(route==='summary')return [{total_copies:s.books.reduce((n,b)=>n+b.total_copies,0),available_copies:s.books.reduce((n,b)=>n+b.available_copies,0),active_loans:s.loans.filter(l=>!l.returned_at).length,overdue_loans:s.loans.filter(l=>!l.returned_at&&new Date(l.due_at.replace(' ','T')+'+08:00')<new Date()).length}];
   if(route==='loans')return s.loans.slice().reverse().map(l=>({...l,title:s.books.find(b=>b.book_id===l.book_id)?.title,name:s.readers.find(r=>r.reader_id===l.reader_id)?.name}));
   if(route==='logs')return s.logs.slice().reverse().slice(0,50);
   throw Error('未知演示接口');
  }
  if(route==='books'){
   const isbn=required(f,'isbn',32),total=integer(f,'total_copies',0);if(total>100000)throw Error('馆藏册数超出范围');if(s.books.some(b=>b.isbn===isbn))throw Error('ISBN 已存在');
   s.books.push({book_id:s.nextBook++,isbn,title:required(f,'title',160),author:required(f,'author',100),total_copies:total,available_copies:total});
  }else if(route==='readers'){
   const student_no=required(f,'student_no',24),phone=String(f.phone||'');if(phone.length>32)throw Error('电话字段过长');if(s.readers.some(r=>r.student_no===student_no))throw Error('演示学号已存在');
   s.readers.push({reader_id:s.nextReader++,student_no,name:required(f,'name',80),phone,created_at:date(Date.now())});
  }else if(route==='book-stock'){
   const b=s.books.find(b=>b.book_id===integer(f,'book_id')),total=integer(f,'total_copies',0);if(!b)throw Error('图书不存在');if(total>100000)throw Error('馆藏册数超出范围');const active=b.total_copies-b.available_copies;if(total<active)throw Error('总册数不能低于当前在借数');b.total_copies=total;b.available_copies=total-active;
  }else if(route==='borrow'){
   const book_id=integer(f,'book_id'),reader_id=integer(f,'reader_id'),b=s.books.find(b=>b.book_id===book_id);if(!b||!s.readers.some(r=>r.reader_id===reader_id))throw Error('图书或读者不存在');if(!b.available_copies)throw Error('该书暂无可借库存');if(s.loans.some(l=>l.book_id===book_id&&l.reader_id===reader_id&&!l.returned_at))throw Error('该读者已有本书的未归还记录');
   const id=s.nextLoan++,now=Date.now();s.loans.push({loan_id:id,book_id,reader_id,borrowed_at:date(now),due_at:date(now+14*86400000),returned_at:null});b.available_copies--;s.logs.push({log_id:s.nextLog++,action:'BORROW',loan_id:id,occurred_at:date(now),detail:'浏览器演示借阅'});
  }else if(route==='return'){
   const loan=s.loans.find(l=>l.loan_id===integer(f,'loan_id'));if(!loan)throw Error('借阅记录不存在');if(loan.returned_at)throw Error('该记录已经归还');loan.returned_at=date(Date.now());s.books.find(b=>b.book_id===loan.book_id).available_copies++;s.logs.push({log_id:s.nextLog++,action:'RETURN',loan_id:loan.loan_id,occurred_at:loan.returned_at,detail:'浏览器演示归还'});
  }else throw Error('未知演示操作');
  assertState(s);save(s);return {ok:true};
 }
 root.LibraryDemo={api:(path,form)=>root.navigator?.locks?.request?root.navigator.locks.request(KEY,()=>dispatch(path,form)):Promise.resolve().then(()=>dispatch(path,form)),reset:async()=>save(seed())};
})(typeof window==='undefined'?globalThis:window);
