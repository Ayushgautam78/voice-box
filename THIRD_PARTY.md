# Third-party models, voices and software

| Part | Source | Licence | Changes |
|---|---|---|---|
| Speech model | [Chatterbox Nano](https://huggingface.co/ResembleAI/chatterbox-nano), Resemble AI | MIT | Fine-tuned on Indian-accented English, converted to ONNX, some weights stored as 16-bit |
| Natural talking model | [Chatterbox Turbo](https://huggingface.co/ResembleAI/chatterbox-turbo), Resemble AI | MIT | Converted to ONNX, weights stored as 8-bit and 16-bit |
| Fine-tuning data | [Mozilla Common Voice](https://commonvoice.mozilla.org), Indian accent subset | CC0 | |
| Speech tokenizer, speaker encoder and flow code | CosyVoice / S3Tokenizer / CAMPPlus, as shipped with Chatterbox | Apache-2.0 / MIT | Converted to ONNX |
| Noise remover | [DPDFNet](https://huggingface.co/Ceva-IP/DPDFNet), Ceva | Apache-2.0 | None |
| Word checker | [Whisper base.en](https://huggingface.co/openai/whisper-base.en), OpenAI | MIT (Apache-2.0 on Hugging Face) | Converted to ONNX |
| Hindi voices | [Kokoro-82M](https://huggingface.co/hexgrad/Kokoro-82M), ONNX by onnx-community | Apache-2.0 | Weights stored as 16-bit |
| Hindi word list | [wordfreq](https://github.com/rspeer/wordfreq) | Apache-2.0 code, CC BY-SA 4.0 data | Pronunciations added |
| English voices | [CMU ARCTIC](http://festvox.org/cmu_arctic/) and [CMU INDIC](http://festvox.org/cmu_indic/) | Free for any use, notices below | Modified: voice characteristics derived from the recordings |
| Interface font | [Bricolage Grotesque](https://github.com/ateliertriay/bricolage) | OFL 1.1 | None |
| Runtime | [ONNX Runtime](https://github.com/microsoft/onnxruntime), Microsoft | MIT | None |

Built-in voice names are invented; they are not the speakers' names. Speakers' gender labels come from pitch, and some regional labels from the speaker's language.

## Sounds

Recordings from [FSD50K](https://zenodo.org/records/4060432) (Freesound), each published as CC0, trimmed and cleaned. Other reactions were made with the models above or generated. With thanks to:

- "Sneeze 02.aiff" by SoundCollectah ([167641](https://freesound.org/s/167641/))
- "Sneeze Female x3 JGray.wav" by JGrayArt ([156844](https://freesound.org/s/156844/))
- "Sniffles_09.wav" by Adam_N ([346670](https://freesound.org/s/346670/))
- "clean wet gulps.wav" by Wizage ([418853](https://freesound.org/s/418853/))
- "heavy_breathing_1.wav" by ShaneF91 ([386573](https://freesound.org/s/386573/))
- "female deep breathing.aif" by Walter_Odington ([18631](https://freesound.org/s/18631/))
- "Crying Male" by aslamshoev ([343411](https://freesound.org/s/343411/))
- "women cry.wav" by LittleFinny ([238250](https://freesound.org/s/238250/))
- "pandoramachineannalisaloefflerscreams_02.flac" by pushkin ([241592](https://freesound.org/s/241592/))
- "yay.mp3" by zut50 ([162395](https://freesound.org/s/162395/))
- "woman humming" by PSsoundproject ([183565](https://freesound.org/s/183565/))
- "Burp 1" by tehteho ([399753](https://freesound.org/s/399753/))
- "Farts_34.wav" by penetrermind ([435283](https://freesound.org/s/435283/))
- "snoring.wav" by justinstroud ([180148](https://freesound.org/s/180148/))
- "SFX Player Action: Yawn Two" by trullilulli ([422652](https://freesound.org/s/422652/))
- "6_veryheavybreath.wav" by mariiao2 ([240362](https://freesound.org/s/240362/))
- "Applause, polite, short, echoey space" by peridactyloptrix ([196097](https://freesound.org/s/196097/))
- "clapping sound made by me2" by LIONGIRL ([428892](https://freesound.org/s/428892/))
- "9mm pistol shot" by michorvath ([427592](https://freesound.org/s/427592/))
- "Explosion.wav" by morganpurkis ([388329](https://freesound.org/s/388329/))
- "Rain Distant Thunder" by GeronimoGeronimo ([243757](https://freesound.org/s/243757/))
- "Footsteps on concrete" by callumgrgbrrgbrvb ([431902](https://freesound.org/s/431902/))
- "Big door creak.wav" by jemburyturner ([273466](https://freesound.org/s/273466/))
- "door metal big heavy close kinda slam thud echo offmic.wav" by kyles ([406197](https://freesound.org/s/406197/))
- "Dogs Barking.wav" by Mrthenoronha ([420451](https://freesound.org/s/420451/))
- "cat meow II" by tuberatanka ([110010](https://freesound.org/s/110010/))
- "Seven branches are breaking (short), close up, H6.wav" by Bini_trns ([354095](https://freesound.org/s/354095/))
- "Old fashioned phone ringing" by Vortichez ([432689](https://freesound.org/s/432689/))
- "Breaking Glass Stereo" by GN2013 ([199906](https://freesound.org/s/199906/))
- "Nissan Altima car horn honk (raw)" by ChrisReierson ([433578](https://freesound.org/s/433578/))
- "BerlinGameScene.com Crowd Cheer 3" by BerlinGameScene ([267247](https://freesound.org/s/267247/))
- "Audience_Laughing41.wav" by Alcappuccino ([262979](https://freesound.org/s/262979/))
- "Knock_3b.wav" by Adam_N ([144946](https://freesound.org/s/144946/))
- "owl.wav" by Anthousai ([398734](https://freesound.org/s/398734/))
- "ZIPPER 10.wav" by rafaelawho ([393456](https://freesound.org/s/393456/))
- "Rain.wav" by glitterglass ([420469](https://freesound.org/s/420469/))
- "wind8.m4a" by tonik-95 ([420324](https://freesound.org/s/420324/))
- "DoorBell8.wav" by FrogPrince79 ([203945](https://freesound.org/s/203945/))
- "Churchbell 2" by derjuli ([426216](https://freesound.org/s/426216/))
- "AMB_Siren_Police_Misc_Stationary_001.wav" by conleec ([159743](https://freesound.org/s/159743/))
- "answering_machine_beep.wav" by pillonoise ([160775](https://freesound.org/s/160775/))
- "Forest Birds singing" by Maxyspb ([427085](https://freesound.org/s/427085/))
- "Typing.mp3" by noblerinthemind ([364116](https://freesound.org/s/364116/))
- "Double Whoosh" by qubodup ([60028](https://freesound.org/s/60028/))
- "iPhone Camera Capture.wav" by pooky1 ([431588](https://freesound.org/s/431588/))

## Chatterbox licence

MIT License

Copyright (c) 2025 Resemble AI

Permission is hereby granted, free of charge, to any person obtaining a copy
of this software and associated documentation files (the "Software"), to deal
in the Software without restriction, including without limitation the rights
to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
copies of the Software, and to permit persons to whom the Software is
furnished to do so, subject to the following conditions:

The above copyright notice and this permission notice shall be included in all
copies or substantial portions of the Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
SOFTWARE.

## CMU ARCTIC notice


This voice is free for use for any purpose (commercial or otherwise)
subject to the pretty light restrictions detailed below.

############################################################################
###                                                                       ##
###                     Carnegie Mellon University                        ##
###                         Copyright (c) 2005                            ##
###                        All Rights Reserved.                           ##
###                                                                       ##
###  Permission to use, copy, modify,  and licence this software and its  ##
###  documentation for any purpose, is hereby granted without fee,        ##
###  subject to the following conditions:                                 ##
###   1. The code must retain the above copyright notice, this list of    ##
###      conditions and the following disclaimer.                         ##
###   2. Any modifications must be clearly marked as such.                ##
###   3. Original authors' names are not deleted.                         ##
###                                                                       ##
###  THE AUTHORS OF THIS WORK DISCLAIM ALL WARRANTIES WITH REGARD TO      ##
###  THIS SOFTWARE, INCLUDING ALL IMPLIED WARRANTIES OF MERCHANTABILITY   ##
###  AND FITNESS, IN NO EVENT SHALL THE AUTHORS BE LIABLE FOR ANY         ##
###  SPECIAL, INDIRECT OR CONSEQUENTIAL DAMAGES OR ANY DAMAGES            ##
###  WHATSOEVER RESULTING FROM LOSS OF USE, DATA OR PROFITS, WHETHER IN   ##
###  AN ACTION OF CONTRACT, NEGLIGENCE OR OTHER TORTIOUS ACTION,          ##
###  ARISING OUT OF OR IN CONNECTION WITH THE USE OR PERFORMANCE OF       ##
###  THIS SOFTWARE.                                                       ##
###                                                                       ##
############################################################################
###                                                                       ##
###  See http://www.festvox.org/cmu_arctic/ for more details              ##
###                                                                       ##
############################################################################



## CMU INDIC notice

                  Language Technologies Institute                      
                     Carnegie Mellon University                        
                       Copyright (c) 2009-2017
                        All Rights Reserved.                           
                                                                       
  Permission is hereby granted, free of charge, to use and distribute  
  this data, software and its documentation without restriction, including   
  without limitation the rights to use, copy, modify, merge, publish,  
  distribute, sublicense, and/or sell copies of this work, and to      
  permit persons to whom this work is furnished to do so, subject to   
  the following conditions:                                            
   1. The code must retain the above copyright notice, this list of    
      conditions and the following disclaimer.                         
   2. Any modifications must be clearly marked as such.                
   3. Original authors' names are not deleted.                         
   4. The authors' names are not used to endorse or promote products   
      derived from this software without specific prior written        
      permission.                                                      
                                                                       
  CARNEGIE MELLON UNIVERSITY AND THE CONTRIBUTORS TO THIS WORK         
  DISCLAIM ALL WARRANTIES WITH REGARD TO THIS SOFTWARE, INCLUDING      
  ALL IMPLIED WARRANTIES OF MERCHANTABILITY AND FITNESS, IN NO EVENT   
  SHALL CARNEGIE MELLON UNIVERSITY NOR THE CONTRIBUTORS BE LIABLE      
  FOR ANY SPECIAL, INDIRECT OR CONSEQUENTIAL DAMAGES OR ANY DAMAGES    
  WHATSOEVER RESULTING FROM LOSS OF USE, DATA OR PROFITS, WHETHER IN   
  AN ACTION OF CONTRACT, NEGLIGENCE OR OTHER TORTIOUS ACTION,          
  ARISING OUT OF OR IN CONNECTION WITH THE USE OR PERFORMANCE OF       
  THIS SOFTWARE.                                                       
